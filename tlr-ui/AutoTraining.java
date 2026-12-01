package tlr.preview;

import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class AutoTraining implements View.OnAttachStateChangeListener {
    static final long ENABLED = 0x7DFF1B0L;
    static final long EMERGENCY = 0x857DBF4L;
    private static final long REQUEST = 0x8884200L;
    private static final long REPLY = 0x7DFF198L;
    private static final long BATTLE_SEQUENCE = REQUEST + 20;
    private static final int PROTECT_FINISH = 8;
    private static final int TARGET_TURNS = 30;
    private static final int REVIVE_WAIT_TURNS = 3;
    private static final int ACTION_WIDTH = 164;
    private static final int ACTION_COUNT = 2760;
    private static final long ATTACK = 1L << 33;
    private static final long HEAL_HP = 1L << 35;
    private static final long COMBAT = 1L << 45;
    private static final long MYSTIC = 1L << 46;
    private static final long ITEM = 1L << 47;
    private static final long REVIVE = 1L << 49;
    // The native union and unit death checks both test status IDs 1 and 2.
    private static final int DOWN_STATUS = (1 << 1) | (1 << 2);

    private final OverlaySettings settings;
    private final ClassLoader loader;
    private volatile HandlerThread thread;
    private GameProficiency.Memory memory;
    private long actionTable;
    private ByteBuffer actions;
    private int handled;
    private int battleSequence;
    private int previousTurn = -1;
    private long previousHp;
    private long observedDamage = -1;
    private final int[] submittedOffense = new int[8];
    private final int[] availableOffense = new int[8];
    private int previousCapacity;
    private int damageSamples;
    private double damagePerOffense;
    private boolean protectFinish;
    private int stalledDangerTurns;
    private int stabilizeUntil = -1;
    private int reviveWaitStart = -1;
    private boolean loggedError;
    private boolean emergencyShown;
    private android.content.Context context;

    AutoTraining(OverlaySettings settings, ClassLoader loader) {
        this.settings = settings;
        this.loader = loader;
    }

    @Override public void onViewAttachedToWindow(View view) {
        context = view.getContext().getApplicationContext();
        HandlerThread next = new HandlerThread("TLRAutoTraining");
        next.start();
        thread = next;
        Handler handler = new Handler(next.getLooper());
        handler.post(new Runnable() {
            @Override public void run() {
                if (thread != next) return;
                boolean active = false;
                try {
                    active = poll();
                    loggedError = false;
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    closeMemory();
                    if (!loggedError) {
                        Log.w("TLRAutoTraining", "Could not read battle or submit a training command", failure);
                        loggedError = true;
                    }
                }
                if (thread == next) handler.postDelayed(this, active ? 30 : 250);
            }
        });
    }

    @Override public void onViewDetachedFromWindow(View view) {
        HandlerThread current = thread;
        thread = null;
        if (current != null) {
            Handler handler = new Handler(current.getLooper());
            handler.post(() -> {
                if (thread == null) closeMemory();
                current.quit();
            });
        }
    }

    private synchronized boolean poll() throws IOException, ReflectiveOperationException {
        boolean emergency = settings.trainingEmergency();
        if (emergency != emergencyShown) {
            emergencyShown = emergency;
            int saved = settings.current(OverlaySettings.Setting.ENEMY_ATTACK);
            String value = String.format(java.util.Locale.US, "%.1f", saved / 10.0);
            String message = emergency ? "Auto Training: enemy damage reduced to 0.1x"
                    : "Auto Training: enemy damage restored to " + value + "x";
            android.content.Context target = context;
            new Handler(android.os.Looper.getMainLooper()).post(
                    () -> Toast.makeText(target, message, Toast.LENGTH_LONG).show());
        }
        if (settings.readInt(ENABLED) != 1 || !settings.isInBattle()) {
            previousTurn = -1;
            observedDamage = -1;
            damageSamples = 0;
            damagePerOffense = 0;
            java.util.Arrays.fill(submittedOffense, 0);
            java.util.Arrays.fill(availableOffense, 0);
            previousCapacity = 0;
            protectFinish = false;
            reviveWaitStart = -1;
            stalledDangerTurns = 0;
            stabilizeUntil = -1;
            closeMemory();
            return false;
        }
        if (memory == null) memory = new GameProficiency.Memory(loader);
        int sequence = memory.read(memory.base + BATTLE_SEQUENCE, 4).getInt();
        if (sequence != battleSequence) {
            battleSequence = sequence;
            previousTurn = -1;
            observedDamage = -1;
            damageSamples = 0;
            damagePerOffense = 0;
            java.util.Arrays.fill(submittedOffense, 0);
            java.util.Arrays.fill(availableOffense, 0);
            previousCapacity = 0;
            protectFinish = false;
            reviveWaitStart = -1;
            stalledDangerTurns = 0;
            stabilizeUntil = -1;
        }
        ByteBuffer request = memory.read(memory.base + REQUEST, 16);
        long window = request.getLong(0);
        int generation = request.getInt(8);
        int target = request.getInt(12);
        if (window == 0 || generation == 0 || generation == handled) return true;
        if (target < 0 || target >= 16) return true;

        Candidate selected = choose(window, target);
        ByteBuffer recheck = memory.read(memory.base + REQUEST, 16);
        if (settings.readInt(ENABLED) != 1 || !settings.isInBattle()
                || memory.read(memory.base + BATTLE_SEQUENCE, 4).getInt() != sequence
                || recheck.getLong(0) != window || recheck.getInt(8) != generation
                || recheck.getInt(12) != target) return true;

        if (selected != null) {
            ByteBuffer reply = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);
            reply.putInt(generation | selected.index
                    | ((protectFinish || previousTurn <= stabilizeUntil) ? PROTECT_FINISH : 0));
            settings.writeBytes(REPLY, reply.array());
            if (selected.union >= 0) submittedOffense[selected.union] = selected.offense;
        } else {
            Log.w("TLRAutoTraining", "No verified training command for this list. Manual selection remains available.");
        }
        handled = generation;
        return true;
    }

    private synchronized void closeMemory() {
        if (memory != null) {
            try {
                memory.close();
            } catch (IOException ignored) {}
        }
        memory = null;
        actions = null;
        actionTable = 0;
    }

    private Candidate choose(long window, int target) throws IOException, ReflectiveOperationException {
        ByteBuffer list = memory.read(window + 0x2d0, 12);
        int count = list.getInt(8);
        if (count < 1 || count > 5) return null;
        ByteBuffer items = memory.read(list.getLong(0), count * 104);
        long plan = memory.plan();
        ByteBuffer tables = memory.read(memory.pointer(plan + 0x28), 316 * 64);
        ByteBuffer menu = table(tables, 184, 3084, 8);
        ByteBuffer unions = table(tables, 236, 700, 16);
        ByteBuffer units = table(tables, 238, 724, 80);
        long actionAddress = tableAddress(tables, 72, ACTION_WIDTH, ACTION_COUNT);
        if (actions == null || actionTable != actionAddress) {
            actions = memory.read(actionAddress, ACTION_WIDTH * ACTION_COUNT);
            actionTable = actionAddress;
        }
        ByteBuffer player = table(tables, 245, 528, 404);
        ByteBuffer direction = table(tables, 70, 76, 1);
        int swift = direction.getInt(28);
        int peerless = direction.getInt(44);
        int turn = table(tables, 182, 1228, 1).getInt(0x44);
        int kos = table(tables, 315, 24, 1).getShort(16) & 0xffff;
        if (turn < 0 || turn > 10000 || swift >= 0 || peerless <= 0) return null;

        int living = 0;
        int fallen = 0;
        boolean memberDown = false;
        int lowHealth = 0;
        long hp = 0;
        for (int i = 0; i < 16; i++) {
            int row = i * 700;
            if (unions.get(row) == 0) continue;
            int current = unions.getInt(row + 288);
            if (i >= 8) {
                hp += Math.max(current, 0);
                continue;
            }
            if (unions.getShort(row + 2) == 1) continue;
            if (current <= 0 || (unions.getInt(row + 0x184) & DOWN_STATUS) != 0) {
                fallen++;
                continue;
            }
            living++;
            int max = unions.getInt(row + 292);
            if (max > 0 && 3L * current <= max) lowHealth++;
            for (int member = 0; member < 5; member++) {
                int unit = unions.getShort(row + 14 + member * 2);
                if (unit >= 0 && unit < 40 && units.get(unit * 724) != 0
                        && (units.getInt(unit * 724 + 0x1c0) & DOWN_STATUS) != 0) memberDown = true;
            }
        }
        if (previousTurn < 0 || turn < previousTurn) {
            observedDamage = -1;
            damageSamples = 0;
            damagePerOffense = 0;
            reviveWaitStart = -1;
        }
        else if (turn > previousTurn) {
            long lastTurnDamage = Math.max(0, (previousHp - hp) / (turn - previousTurn));
            boolean stalledAndInDanger = fallen > 0 && living <= 2 && previousHp > 0
                    && lastTurnDamage * 100 < previousHp;
            stalledDangerTurns = stalledAndInDanger ? stalledDangerTurns + 1 : 0;
            if (stalledDangerTurns >= 2) stabilizeUntil = turn + 2;
            observedDamage = observedDamage < 0 ? lastTurnDamage : (observedDamage + lastTurnDamage) / 2;
            int previousOffense = 0;
            for (int offense : submittedOffense) previousOffense += offense;
            if (turn == previousTurn + 1 && lastTurnDamage > 0 && previousOffense > 0) {
                double sample = (double) lastTurnDamage / previousOffense;
                sample = Math.max(0.1, Math.min(10.0, sample));
                damagePerOffense = damageSamples == 0 ? (1.0 + sample) / 2
                        : damagePerOffense * 0.75 + sample * 0.25;
                damageSamples = 1;
            }
        }
        if (turn != previousTurn) {
            previousCapacity = 0;
            for (int offense : availableOffense) previousCapacity += offense;
            java.util.Arrays.fill(availableOffense, 0);
            java.util.Arrays.fill(submittedOffense, 0);
        }
        previousTurn = turn;
        previousHp = hp;
        boolean close = hp > 0 && observedDamage >= hp;
        boolean alliesDown = fallen != 0 || memberDown;
        boolean predictedFinish = observedDamage > 0 && hp <= observedDamage * 2;
        if (!alliesDown) reviveWaitStart = -1;
        else if (hp > 0 && (predictedFinish || protectFinish) && reviveWaitStart < 0)
            reviveWaitStart = turn;
        boolean waitingForRevive = reviveWaitStart >= 0 && turn - reviveWaitStart < REVIVE_WAIT_TURNS;
        protectFinish = hp > 0 && (predictedFinish || (protectFinish && waitingForRevive));
        int turnsLeft = Math.max(1, TARGET_TURNS - turn + 1);
        double correction = damageSamples == 0 ? 1.0 : damagePerOffense;
        double turnBudget = (double) hp / turnsLeft;
        // Capacity uses the best available attacks, even on turns spent holding back.
        double capacity = Math.max(previousCapacity * correction, observedDamage);
        boolean urgent = hp > 0 && (turnsLeft == 1 || (capacity > 0
                && turnBudget >= capacity * 0.70));
        if (kos < 25 && !urgent) turnBudget *= 0.85;
        if (target >= 8) {
            int targetHp = unions.getInt(target * 700 + 288);
            if (targetHp > 0) turnBudget = Math.min(turnBudget, targetHp);
        }
        int physicalDefense = 0;
        int mysticDefense = 0;
        int defenders = 0;
        if (target >= 8) {
            for (int member = 0; member < 5; member++) {
                int unit = unions.getShort(target * 700 + 14 + member * 2);
                if (unit < 40 || unit >= 80 || units.get(unit * 724) == 0
                        || (units.getInt(unit * 724 + 0x1c0) & DOWN_STATUS) != 0) continue;
                physicalDefense += Byte.toUnsignedInt(units.get(unit * 724 + 0x9e));
                mysticDefense += Byte.toUnsignedInt(units.get(unit * 724 + 0x9f));
                defenders++;
            }
        }
        physicalDefense /= Math.max(1, defenders);
        mysticDefense /= Math.max(1, defenders);
        int committedOffense = 0;
        for (int offense : submittedOffense) committedOffense += offense;
        boolean revive = fallen != 0 || (memberDown
                && (protectFinish || living <= 1 || lowHealth > 0 || kos >= 25 || close || urgent));
        boolean emergencyHealing = lowHealth > 0 && (living <= 2 || lowHealth * 2 >= living);
        boolean holdForRevive = waitingForRevive && !urgent;

        Candidate best = null;
        int bestScore = Integer.MIN_VALUE;
        int fallback = -1;
        StringBuilder diagnostics = new StringBuilder();
        for (int index = 0; index < count; index++) {
            int item = index * 104;
            if (items.get(item + 0x3e) != 0) continue;
            if (fallback < 0) fallback = index;
            int row = items.getInt(item + 0x34);
            int command = items.getInt(item + 0x38);
            if (row < 0 || row >= 8 || command < 0) continue;
            int commandRow = row * 3084;
            int union = menu.getInt(commandRow);
            if (union < 0 || union >= 8 || unions.get(union * 700) == 0) continue;
            int block = findBlock(menu, commandRow, target);
            int slot = findSlot(menu, block, command);
            if (slot < 0) continue;
            Candidate candidate = readCandidate(tables, player, menu, block, slot, units, unions,
                    union, index, swift, peerless, physicalDefense, mysticDefense);
            boolean reviveTarget = revive && (target >= 8 || unions.getShort(target * 700 + 2) != 1);
            if (candidate == null) continue;
            if (target >= 8)
                availableOffense[union] = Math.max(availableOffense[union], candidate.offense);
            double projected = (committedOffense - submittedOffense[union] + candidate.offense) * correction;
            boolean risksEarlyKill = hp > 0 && candidate.offense > 0
                    && projected >= hp * 0.85 && turnsLeft > 2;
            int score = candidate.score(reviveTarget, urgent, holdForRevive, emergencyHealing,
                    projected, turnBudget, risksEarlyKill);
            diagnostics.append(" [").append(index).append(":u").append(union)
                    .append(" atk=").append(candidate.offense).append(" train=").append(candidate.training)
                    .append(" unlock=").append(candidate.fallbackArts).append(" actors=").append(candidate.actions)
                    .append(" revive=").append(candidate.revives).append(" heal=").append(candidate.heals)
                    .append(" score=").append(score).append(']');
            if (best == null || score > bestScore) {
                best = candidate;
                bestScore = score;
            }
        }
        Log.i("TLRAutoTraining", String.format(java.util.Locale.US,
                "turn=%d target=%d enemyHP=%d KO=%d living=%d down=%d avgDamage=%d correction=%.2f capacity=%.1f budget=%.1f urgent=%s protection=%s chosen=%d%s",
                turn, target, hp, kos, living, fallen, observedDamage, correction, capacity, turnBudget,
                urgent, protectFinish, best != null ? best.index : fallback, diagnostics));
        return best == null && fallback >= 0 ? new Candidate(fallback, -1) : best;
    }

    // The game takes the first target block with this ID.
    private static int findBlock(ByteBuffer menu, int row, int target) {
        for (int i = 0; i < 8; i++) {
            int base = row + i * 384;
            if (menu.getInt(base + 4) == target) return base;
        }
        return -1;
    }

    private static int findSlot(ByteBuffer menu, int block, int command) {
        if (block < 0) return -1;
        int matched = -1;
        for (int slot = 0; slot < 5; slot++) {
            if (menu.getInt(block + 8 + slot * 4) != command) continue;
            if (matched >= 0) return -1;
            matched = slot;
        }
        return matched;
    }

    private Candidate readCandidate(ByteBuffer tables, ByteBuffer player, ByteBuffer menu, int block,
            int slot, ByteBuffer units, ByteBuffer unions, int union, int index, int swift, int peerless,
            int physicalDefense, int mysticDefense)
            throws IOException, ReflectiveOperationException {
        Candidate result = new Candidate(index, union);
        int formation = unions.getShort(union * 700 + 12);
        for (int member = 0; member < 5; member++) {
            int id = menu.getInt(block + 88 + member * 60 + slot * 4);
            if (id == -1) continue;
            if (id < 0 || id >= ACTION_COUNT) return null;
            int unit = unions.getShort(union * 700 + 14 + member * 2);
            if (unit < 0 || unit >= 40 || units.get(unit * 724) == 0
                    || (units.getInt(unit * 724 + 0x1c0) & DOWN_STATUS) != 0) continue;
            int memberId = units.getShort(unit * 724 + 10);
            int entry = id * ACTION_WIDTH;
            long flags = actions.getLong(entry + 108);
            boolean mystic = (flags & MYSTIC) != 0;
            int attackPower = Byte.toUnsignedInt(units.get(unit * 724 + (mystic ? 0x9d : 0x9c)));
            int weapon = units.get(unit * 724 + 266) & 255;
            boolean reviveArt = (flags & REVIVE) != 0;
            boolean attack = (flags & ATTACK) != 0;
            boolean trains = false;
            int rank = actions.get(entry + 20);
            if ((flags & (COMBAT | MYSTIC | ITEM)) != 0 && memberId >= 0 && memberId < 404) {
                int param = memberId * 528;
                int usableRow = player.getShort(param + 498);
                if (usableRow < 0 || usableRow >= 404) return null;
                ByteBuffer usable = row(tables, 254, 1056, 404, usableRow);
                int known = knownSlot(usable, actions.getShort(entry + 18));
                if (known < 0 || usable.get(800 + known) != 0 || usable.get(400 + known) == 0) return null;
                trains = trainsArt(tables, player, param, entry, flags, swift, peerless);
                int category = actions.getShort(entry + 44);
                if (!trains && attack && (flags & COMBAT) != 0 && category >= 1 && category <= 7
                        && actions.get(entry + 46) == 0 && missingHighest(usable, category, weapon))
                    result.fallbackArts++;
            }
            if (reviveArt) {
                result.revives++;
                if (trains) result.reviveTraining++;
            } else {
                if ((flags & HEAL_HP) != 0 && !attack) result.heals++;
                if (trains) result.training++;
            }
            result.actions++;
            if (attack) {
                result.attackers++;
                boolean regular = (flags & (COMBAT | MYSTIC | ITEM)) == 0 && id >= 36 && id <= 56;
                if (!regular) result.attackArts++;
                if (!(regular && formation >= 336 && formation <= 338)) {
                    int power = actions.get(entry + 97) & 255;
                    int defense = mystic ? mysticDefense : physicalDefense;
                    result.offense += estimateDamage(attackPower, power, defense, rank);
                }
            }
        }
        return result;
    }

    // Rough first-turn estimate. Calibration uses the actual change in enemy HP.
    private static int estimateDamage(int attack, int power, int defense, int rank) {
        int base = attack + power;
        return Math.max(1, Math.max(0, base - defense / 2) * (base + 32) / 192
                + Math.max(0, rank));
    }

    private int knownSlot(ByteBuffer usable, int skillType) {
        for (int i = 0; i < 200; i++) {
            int id = usable.getShort(i * 2);
            if (id >= 0 && id < ACTION_COUNT && actions.getShort(id * ACTION_WIDTH + 18) == skillType) return i;
        }
        return -1;
    }

    private boolean trainsArt(ByteBuffer tables, ByteBuffer player, int member, int action, long flags,
            int swift, int peerless) throws IOException, ReflectiveOperationException {
        int category = actions.getShort(action + 44);
        int slot = actions.get(action + 46);
        if (slot < 0 || slot > 15 || actions.get(action + 41) != 0) return false;
        if ((flags & COMBAT) != 0 && category >= 1 && category <= 7) {
            int record = player.getShort(member + 436 + (category - 1) * 2);
            if (record < 0 || record >= 1598) return false;
            ByteBuffer xp = row(tables, 246, 384, 1598, record);
            int at = slot * 24;
            int rank = xp.get(at + 8);
            long direction = (long) xp.getInt(at + 12) + xp.getInt(at + 16);
            return rank >= 1 && rank <= 5 && (rank < 5
                    || (direction > swift && direction < peerless));
        }
        if ((flags & MYSTIC) != 0 && category >= 14 && category <= 20) {
            return unfinishedSpell(tables, 252, 2807,
                    player.getShort(member + 450 + (category - 14) * 2), slot);
        }
        if ((flags & ITEM) != 0 && category >= 21 && category <= 26) {
            return unfinishedSpell(tables, 250, 2406,
                    player.getShort(member + 464 + (category - 21) * 2), slot);
        }
        return false;
    }

    private boolean missingHighest(ByteBuffer usable, int category, int weapon) {
        int highest = -1;
        int requiredLevel = -1;
        for (int id = 0; id < ACTION_COUNT; id++) {
            int action = id * ACTION_WIDTH;
            if ((actions.getLong(action + 108) & COMBAT) == 0 || actions.getShort(action + 44) != category
                    || actions.get(action + 46) < 0 || actions.get(action + 46) > 15
                    || actions.get(action + 20) != 1 || actions.get(action + 21) != 0
                    || actions.getShort(action + 52) != -1 || actions.getInt(action + 56) != -1) continue;
            int requirement = actions.getShort(action + 48);
            if (requirement != -1 && (weapon > 5 || requirement != weapon + 8)) continue;
            int level = requirement == -1 ? (actions.get(action + 47) & 255)
                    : 256 + (actions.get(action + 50) & 255);
            if (level <= requiredLevel) continue;
            highest = actions.getShort(action + 18);
            requiredLevel = level;
        }
        return highest >= 0 && knownSlot(usable, highest) < 0;
    }

    private boolean unfinishedSpell(ByteBuffer tables, int table, int count, int row, int slot)
            throws IOException, ReflectiveOperationException {
        if (row < 0 || row >= count) return false;
        int rank = row(tables, table, 192, count, row).get(slot * 12 + 8);
        return rank >= 1 && rank < 5;
    }

    private long tableAddress(ByteBuffer tables, int index, int width, int count) throws IOException {
        return GameProficiency.tableAddress(tables, index, width, count);
    }

    private ByteBuffer table(ByteBuffer tables, int index, int width, int count)
            throws IOException, ReflectiveOperationException {
        return GameProficiency.sheet(memory, tables, index, width, count);
    }

    private ByteBuffer row(ByteBuffer tables, int index, int width, int count, int row)
            throws IOException, ReflectiveOperationException {
        return memory.read(tableAddress(tables, index, width, count) + (long) row * width, width);
    }

    private static final class Candidate {
        final int index;
        final int union;
        int revives;
        int reviveTraining;
        int heals;
        int training;
        int fallbackArts;
        int actions;
        int attackArts;
        int attackers;
        int offense;

        Candidate(int index, int union) {
            this.index = index;
            this.union = union;
        }

        int score(boolean revive, boolean urgent, boolean holdForRevive, boolean emergencyHealing,
                double projected, double budget, boolean risksEarlyKill) {
            if (revive && revives > 0) {
                if (holdForRevive) return 1_000_000 + revives * 8_000 - offense;
                return 1_000_000 + reviveTraining * 60_000 + revives * 8_000;
            }
            if (emergencyHealing && heals > 0) return 100_000 + heals * 2000 - offense;
            if (revive && holdForRevive) return -offense * 8 - attackers;
            int practice = training + fallbackArts;
            if (urgent) return offense * 20 + practice * 12 - revives - heals;
            int damageCost = (int) Math.min(300, 90 * projected / Math.max(1, budget));
            int excessCost = (int) Math.min(600, 150 * Math.max(0, projected - budget) / Math.max(1, budget));
            int practiceValue = practice == 0 ? 0
                    : 650 + (actions == 1 ? 180 : 0) + practice * 65 - (actions - practice) * 55;
            int regularBonus = practice == 0 && attackers > 0 && attackArts == 0 ? 100 : 0;
            return practiceValue + regularBonus - damageCost - excessCost - attackers * 8
                    - (risksEarlyKill ? 1300 : 0) - revives * 30 - heals * 20;
        }
    }
}
