package tlr.preview;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class GameProficiency {
    static final String MISSING_NAME_PREFIX = "Character #";
    private static final String LIBRARY = "libUE4.so";
    private static final long GLOBAL_RELOCATION = 0x8501fb0L;
    private static final long GLOBAL_STORAGE_OFFSET = 0x8828868L;
    private static final int UNIT_LIMIT = 404;
    private static final int WORD_IMPRESSIONS = 33;
    private static final int WORD_CHARACTER = 36;
    private static final int WORD_CLASSES = 60;
    private static final int IMPRESSIONS = 84;
    private static final int PARTY_UNION = 237;
    private static final int UNIT = 245;
    private static final int WEAPON = 248;
    private static final int STYLE = 249;
    private static final int ITEM = 251;
    private static final int MAGIC = 253;
    private static final int CHARACTER = 262;
    private static final int CLASSES = 263;
    private static final int AWAKENING = 298;
    private static final int BATTLE_PC_ID_OFFSET = 6;
    private static final int CLASS_ID_OFFSET = 10;
    private static final int AWAKENED_OFFSET = 0x20a;
    private static final int ACTION_WIDTH = 164;
    private static final int USABLE_SKILL_WIDTH = 1056;
    private static final int USABLE_SKILL_SLOTS = 200;
    private static final int SKILL_RECORD_SIZE = 12;
    private static final int BASE_LEVEL_OFFSET = 8;
    private static final int ARTS_ROWS = 1598;
    private static final int ARTS_ROW_WIDTH = 384;
    private static final int ART_RECORD_SIZE = 24;
    private static final int[] CATEGORY_ROW_FIELDS = {494, 496, 492, 490};
    private static final int[] CATEGORY_XP_COLUMNS = {56, 84, 32, 4};
    private static final String[] ART_VARIANTS = {"Swift", "Nimble", "Base", "Mighty", "Peerless"};

    static final String[][] LABELS = {
        {"Mystic Arts", "Invocations", "Evocations", "Hexes", "Remedies", "Psionics", "Wards", "Arcana"},
        {"Item Arts", "Herbs", "Potions", "Lotions", "Explosives", "Shards", "Traps"},
        {"Weapons", "Sword", "Katana", "Axe", "Mace", "Spear", "Staff"},
        {"Wield Styles", "One-Handed", "Power Grip", "Dual Wield", "Two-Handed", "Quad Wield", "Dual One-Handed", "Dual Power Grip"}
    };

    private GameProficiency() {}

    static final class PartyUnion {
        final int index, formation;
        final String formationName;
        final int[] members;
        final String[] names;

        PartyUnion(int index, int formation, String formationName, int[] members, String[] names) {
            this.index = index;
            this.formation = formation;
            this.formationName = formationName;
            this.members = members;
            this.names = names;
        }
    }

    static List<PartyUnion> readParty(ClassLoader loader) throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            ByteBuffer battle = memory.read(memory.base + OverlaySettings.IN_BATTLE, 4);
            if (battle.getInt(0) != 0) throw new IOException("Party presets are unavailable in battle.");
            long plan = memory.plan();
            ByteBuffer descriptors = memory.read(memory.pointer(plan + 0x28), (CHARACTER + 1) * 64);
            ByteBuffer strings = memory.read(plan + 0x38, 12);
            ByteBuffer unions = sheet(memory, descriptors, PARTY_UNION, 88, 8);
            ByteBuffer units = sheet(memory, descriptors, UNIT, 528, UNIT_LIMIT);
            ByteBuffer characters = sheet(memory, descriptors, CHARACTER, 128, 1845);
            ByteBuffer words = sheet(memory, descriptors, WORD_CHARACTER, 20, 1389);
            ByteBuffer formations = sheet(memory, descriptors, 78, 72, 346);
            ByteBuffer formationWords = sheet(memory, descriptors, 31, 20, 316);
            Set<Integer> seen = new LinkedHashSet<>();
            List<PartyUnion> party = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                int row = index * 88;
                if (unions.get(row) == 0) continue;
                if (unions.get(row + 1) != 0) continue;
                int formation = unions.getShort(row + 10);
                if (formation < 0 || formation >= 346 || unions.getShort(row + 14) < 0)
                    throw new IOException("The party is not ready to save.");
                String formationName = readWord(memory, formationWords, strings.getLong(0),
                        strings.getInt(8), formations.getShort(formation * 72));
                int[] members = new int[5];
                String[] names = new String[5];
                for (int position = 0; position < 5; position++) {
                    int member = unions.getShort(row + 14 + position * 2);
                    members[position] = member;
                    if (member == -1) continue;
                    if (member < 0 || member >= UNIT_LIMIT || !seen.add(member)
                            || units.get(member * 528 + 1) == 0 || units.get(member * 528 + 8) != index)
                        throw new IOException("A party member is unavailable or has moved.");
                    String name = readName(memory, characters, words, strings.getLong(0),
                            strings.getInt(8), units.getShort(member * 528 + 4));
                    names[position] = name.isEmpty() ? MISSING_NAME_PREFIX + member : name;
                }
                party.add(new PartyUnion(index, formation, formationName, members, names));
            }
            if (party.isEmpty()) throw new IOException("There is no active party to save.");
            party.sort((left, right) -> Short.compare(
                    unions.getShort(left.index * 88 + 82), unions.getShort(right.index * 88 + 82)));
            ByteBuffer current = sheet(memory, descriptors, PARTY_UNION, 88, 8);
            if (!unions.equals(current) || memory.read(memory.base + OverlaySettings.IN_BATTLE, 4).getInt(0) != 0)
                throw new IOException("The party changed. Try again outside battle.");
            return party;
        }
    }

    static String describeLivePartySlots(ClassLoader loader)
            throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            long sheets = memory.pointer(memory.plan() + 0x28);
            ByteBuffer descriptors = memory.read(sheets, (UNIT + 1) * 64);
            ByteBuffer unions = sheet(memory, descriptors, PARTY_UNION, 88, 8);
            ByteBuffer limits = memory.read(memory.pointer(sheets + 0x3ab0), 2);
            StringBuilder text = new StringBuilder("Limits: ")
                    .append(Byte.toUnsignedInt(limits.get(0))).append(" unions, ")
                    .append(Byte.toUnsignedInt(limits.get(1))).append(" members");
            for (int i = 0; i < 8; i++) {
                int row = i * 88;
                if (unions.get(row) == 0) continue;
                text.append("\nSlot ").append(i)
                        .append(unions.get(row + 1) == 0 ? " player" : " guest")
                        .append(" formation=").append(unions.getShort(row + 10))
                        .append(" members=");
                for (int j = 0; j < 5; j++) {
                    if (j != 0) text.append(',');
                    text.append(unions.getShort(row + 14 + j * 2));
                }
            }
            return text.toString();
        }
    }

    static void checkPartyPreset(ClassLoader loader, List<PartyUnion> preset)
            throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            if (memory.read(memory.base + OverlaySettings.IN_BATTLE, 4).getInt(0) != 0)
                throw new IOException("Party presets are unavailable in battle.");
            long sheets = memory.pointer(memory.plan() + 0x28);
            ByteBuffer descriptors = memory.read(sheets, (UNIT + 1) * 64);
            // The game's SystemWork getters read these first two bytes.
            long systemWork = memory.pointer(sheets + 0x3ab0);
            ByteBuffer limits = memory.read(systemWork, 2);
            ByteBuffer units = sheet(memory, descriptors, UNIT, 528, UNIT_LIMIT);
            ByteBuffer unions = sheet(memory, descriptors, PARTY_UNION, 88, 8);
            for (PartyUnion union : preset)
                if (union.index >= 0 && union.index < 8 && unions.get(union.index * 88) != 0
                        && unions.get(union.index * 88 + 1) != 0)
                    throw new IOException("A guest union occupies a saved party slot.");
            checkPartyPreset(preset, units, selectablePartyFormations(memory, descriptors),
                    Byte.toUnsignedInt(limits.get(0)), Byte.toUnsignedInt(limits.get(1)));
        }
    }

    private static Set<Integer> selectablePartyFormations(Memory memory, ByteBuffer descriptors)
            throws IOException, ReflectiveOperationException {
        ByteBuffer formations = sheet(memory, descriptors, 78, 72, 346);
        int inventoryDescriptor = 233 * 64;
        int stride = descriptors.getInt(inventoryDescriptor + 8);
        int count = descriptors.getInt(inventoryDescriptor + 12);
        if (stride < 5 || stride > 256 || count < 0 || count > 65536)
            throw new IOException("Could not read formation unlocks.");
        Set<Integer> owned = new LinkedHashSet<>();
        if (count > 0) {
            ByteBuffer inventory = sheet(memory, descriptors, 233, stride, count);
            Set<Integer> seen = new LinkedHashSet<>();
            for (int row = 0; row < inventory.capacity(); row += stride) {
                int key = inventory.getInt(row);
                if (seen.add(key) && inventory.get(row + 4) != 0) owned.add(key);
            }
        }
        Set<Integer> selectable = new LinkedHashSet<>();
        for (int id = 0; id < 346; id++) {
            int row = id * 72;
            int unlockItem = formations.getInt(row + 8);
            if (formations.get(row + 5) == 1 && unlockItem >= 0 && owned.contains(unlockItem))
                selectable.add(id);
        }
        if (selectable.isEmpty()) selectable.add(0);
        return selectable;
    }

    private static void checkPartyPreset(List<PartyUnion> preset, ByteBuffer units,
            Set<Integer> selectableFormations, int maxUnions, int maxMembers) throws IOException {
        if (preset.isEmpty() || preset.size() > maxUnions)
            throw new IOException("The saved party exceeds the current union limit.");
        Set<Integer> members = new LinkedHashSet<>();
        Set<Integer> indexes = new LinkedHashSet<>();
        for (PartyUnion union : preset) {
            if (union.index < 0 || union.index >= 8 || !indexes.add(union.index)
                    || union.members.length != 5 || union.members[0] < 0)
                throw new IOException("The saved party contains an invalid union.");
            if (!selectableFormations.contains(union.formation))
                throw new IOException("Formation unavailable: " + union.formationName);
            for (int position = 0; position < union.members.length; position++) {
                int member = union.members[position];
                if (member == -1) continue;
                if (member < 0 || member >= UNIT_LIMIT || !members.add(member))
                    throw new IOException("The saved party contains an invalid or duplicate member.");
                if (units.get(member * 528 + 1) == 0)
                    throw new IOException("Member unavailable: " + union.names[position]);
            }
        }
        if (members.size() > maxMembers)
            throw new IOException("The saved party exceeds the current member limit.");
    }

    enum InventoryCategory {
        WEAPONS("Weapons", 127, 128, 1515, 37, 1393, 34),
        SHIELDS("Shields", 127, 128, 1515, 37, 1393, 34),
        ACCESSORIES("Accessories", 127, 128, 1515, 37, 1393, 34),
        CONSUMABLES("Consumables", 137, 28, 60, 45, 61, 21),
        MATERIALS("Materials", 138, 28, 833, 46, 834, 22),
        CAPTURED("Captured Monsters", 139, 64, 394, 47, 395, 21),
        MAPS("Maps", 136, 40, 418, 44, 419, 21),
        WEEKLY("Weekly", 136, 40, 418, 44, 419, 21),
        DAILY("Daily", 136, 40, 418, 44, 419, 21);

        final String label;
        final int table, width, rows, words, wordRows, hiddenOffset;

        InventoryCategory(String label, int table, int width, int rows, int words, int wordRows, int hiddenOffset) {
            this.label = label;
            this.table = table;
            this.width = width;
            this.rows = rows;
            this.words = words;
            this.wordRows = wordRows;
            this.hiddenOffset = hiddenOffset;
        }

        boolean equipment() { return table == 127; }
        boolean singleItem() { return equipment() || table == 136; }
        @Override public String toString() { return label; }
    }

    static final class InventoryItem {
        final int key;
        final String name;

        InventoryItem(int key, String name) {
            this.key = key;
            this.name = name;
        }

        @Override public String toString() { return name; }
    }

    static List<InventoryItem> inventoryItems(ClassLoader loader, InventoryCategory category)
            throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            long plan = memory.plan();
            ByteBuffer descriptors = memory.read(memory.pointer(plan + 0x28), (category.table + 1) * 64);
            ByteBuffer strings = memory.read(plan + 0x38, 12);
            ByteBuffer rows = sheet(memory, descriptors, category.table, category.width, category.rows);
            ByteBuffer words = sheet(memory, descriptors, category.words, 20, category.wordRows);
            ByteBuffer equipmentCategories = category.equipment() ? sheet(memory, descriptors, 126, 32, 160) : null;
            List<InventoryItem> items = new ArrayList<>();
            for (int i = category.equipment() ? 1 : 0; i < category.rows; i++) {
                int row = i * category.width;
                if (category.table == 136) {
                    boolean allowed = category == InventoryCategory.MAPS ? i >= 111 && i <= 164
                            : category == InventoryCategory.WEEKLY ? i >= 226 && i <= 255
                            : i >= 256 && i <= 285;
                    if (!allowed) continue;
                } else if (rows.get(row + category.hiddenOffset) != 0) continue;
                if (equipmentCategories != null) {
                    int group = rows.getShort(row + 36);
                    if (group < 0 || group >= 160) continue;
                    int type = equipmentCategories.getShort(group * 32 + 4);
                    boolean matches = category == InventoryCategory.WEAPONS ? type >= 0 && type <= 2
                            : type == (category == InventoryCategory.SHIELDS ? 3 : 4);
                    if (!matches) continue;
                }
                String name = readWord(memory, words, strings.getLong(0), strings.getInt(8), rows.getShort(row));
                if (!name.isEmpty() && !"/".equals(name) && !"Dummy".equalsIgnoreCase(name)) {
                    items.add(new InventoryItem(category.table << 16 | i, name));
                }
            }
            items.sort((left, right) -> left.name.compareToIgnoreCase(right.name));
            return items;
        }
    }

    static List<String> battleStatuses(ClassLoader loader, int memberId)
            throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            List<String> statuses = new ArrayList<>();
            long state = memory.base + OverlaySettings.IN_BATTLE;
            if (memory.read(state, 4).getInt() == 0) return statuses;
            long plan = memory.plan();
            long sheets = memory.pointer(plan + 0x28);
            ByteBuffer descriptors = memory.read(sheets, 239 * 64);
            int unitWidth = descriptors.getInt(238 * 64 + 8);
            int unitCount = descriptors.getInt(238 * 64 + 12);
            long unitTable = descriptors.getLong(238 * 64 + 0x30);
            if (unitWidth < 0x248 || unitWidth > 4096 || unitCount < 40)
                throw new IOException("Invalid battle unit table");
            ByteBuffer units = memory.read(unitTable, 40 * unitWidth);
            int battleSlot = -1;
            for (int i = 0; i < 40; i++) {
                int row = i * unitWidth;
                if (units.get(row) != 0 && (units.get(row + 1) & 1) != 0
                        && units.getShort(row + 10) == memberId) {
                    battleSlot = i;
                    break;
                }
            }
            if (battleSlot < 0) return java.util.Collections.singletonList("Not in this battle");
            ByteBuffer strings = memory.read(plan + 0x38, 12);
            ByteBuffer words = sheet(memory, descriptors, 34, 20, 129);
            ByteBuffer unitLabels = sheet(memory, descriptors, 87, 80, 64);
            readStatuses(memory, statuses, units, battleSlot * unitWidth + 0x1c0, unitLabels, words, strings, "");
            int unionDescriptor = 236 * 64;
            int unionWidth = descriptors.getInt(unionDescriptor + 8);
            int union = battleSlot / 5;
            if (unionWidth < 0x20c || unionWidth > 4096 || union >= descriptors.getInt(unionDescriptor + 12))
                throw new IOException("Invalid battle union table");
            ByteBuffer unionStatus = memory.read(descriptors.getLong(unionDescriptor + 0x30)
                    + (long) union * unionWidth + 0x184, 136);
            ByteBuffer unionLabels = sheet(memory, descriptors, 85, 80, 64);
            readStatuses(memory, statuses, unionStatus, 0, unionLabels, words, strings, " (Union)");
            if (memory.read(state, 4).getInt() == 0) return java.util.Collections.emptyList();
            if (statuses.isEmpty()) statuses.add("No active effects");
            return statuses;
        }
    }

    private static void readStatuses(Reader memory, List<String> result, ByteBuffer state, int row,
            ByteBuffer labels, ByteBuffer words, ByteBuffer strings, String suffix)
            throws IOException, ReflectiveOperationException {
        long active = state.getLong(row);
        for (int i = 1; i < 64; i++) {
            if ((active & (1L << i)) == 0) continue;
            String name = readWord(memory, words, strings.getLong(0), strings.getInt(8), labels.getShort(i * 80));
            name = name.replaceAll("\\uE01B.{0,2}|[\\uE000-\\uF8FF]", "").trim();
            if (name.isEmpty() || "None".equals(name) || "/".equals(name)) continue;
            int timer = state.getShort(row + 8 + i * 2);
            result.add(name + suffix + (timer > 0 ? " · " + timer + "t" : ""));
        }
    }

    static List<String> enemyHealth(ClassLoader loader) throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            long state = memory.base + OverlaySettings.IN_BATTLE;
            if (memory.read(state, 4).getInt() == 0) return java.util.Collections.emptyList();
            long plan = memory.plan();
            long sheets = memory.pointer(plan + 0x28);
            long descriptor = sheets + 0x3b80;
            ByteBuffer table = memory.read(descriptor, 64);
            int width = table.getInt(8);
            int count = Math.min(table.getInt(12), 80);
            long address = table.getLong(0x30);
            if (width < 28 || width > 4096 || count < 40) throw new IOException("Invalid battle unit table");
            List<String> health = new ArrayList<>();
            if (count == 40) return health;
            ByteBuffer rows = memory.read(address + 40L * width, (count - 40) * width);
            if (memory.read(state, 4).getInt() == 0 || memory.pointer(descriptor + 0x30) != address)
                return java.util.Collections.emptyList();
            ByteBuffer descriptors = memory.read(sheets, (CHARACTER + 1) * 64);
            ByteBuffer monsterTable = memory.read(sheets + 0x40c0, 64);
            ByteBuffer unionDescriptor = memory.read(sheets + 236 * 64L, 64);
            int unionWidth = unionDescriptor.getInt(8);
            int unionCount = unionDescriptor.getInt(12);
            if (unionWidth < 0x128 || unionWidth > 4096 || unionCount < 16)
                throw new IOException("Invalid enemy union table");
            ByteBuffer battleUnions = memory.read(unionDescriptor.getLong(0x30) + 8L * unionWidth, 8 * unionWidth);
            ByteBuffer characters = sheet(memory, descriptors, CHARACTER, 128, 1845);
            ByteBuffer words = sheet(memory, descriptors, WORD_CHARACTER, 20, 1389);
            ByteBuffer strings = memory.read(plan + 0x38, 12);
            boolean[] shown = new boolean[8];
            for (int i = 40; i < count; i++) {
                int row = (i - 40) * width;
                if (rows.get(row) == 0 || (rows.get(row + 1) & 1) == 0
                        || (rows.getShort(row + 10) == -1 && rows.getShort(row + 12) == -1)) continue;
                int union = i / 5 - 8;
                int unionRow = union * unionWidth;
                if (shown[union] || battleUnions.get(unionRow) == 0) continue;
                int maximum = battleUnions.getInt(unionRow + 0x124);
                if (maximum <= 0) continue;
                shown[union] = true;
                String name = "Enemy " + (i - 39);
                int monster = rows.getShort(row + 12);
                int monsterWidth = monsterTable.getInt(8);
                if (monster >= 0 && monster < monsterTable.getInt(12) && monsterWidth >= 2 && monsterWidth <= 4096) {
                    int character = memory.read(monsterTable.getLong(0x30) + (long) monster * monsterWidth, 2).getShort();
                    String found = readName(memory, characters, words, strings.getLong(0), strings.getInt(8), character);
                    if (!found.startsWith(MISSING_NAME_PREFIX)) name = found + " #" + (i - 39);
                }
                health.add(String.format(java.util.Locale.US, "%s   %,d / %,d",
                        name, Math.max(0, battleUnions.getInt(unionRow + 0x120)), maximum));
            }
            return health;
        }
    }

    interface Reader {
        ByteBuffer read(long address, int size) throws IOException, ReflectiveOperationException;

        default long pointer(long address) throws IOException, ReflectiveOperationException {
            return read(address, 8).getLong(0);
        }
    }

    static final class Member {
        final int id;
        final String name;
        final boolean active;
        final int[][] levels;
        final String[][] categoryXp;
        final String awakening;
        final String focus;
        final ClassInfo job;
        final Set<String> combatArts;

        Member(int id, String name, boolean active, int[][] levels, String[][] categoryXp,
                String awakening, String focus, ClassInfo job, Set<String> combatArts) {
            this.id = id;
            this.name = name;
            this.active = active;
            this.levels = levels;
            this.categoryXp = categoryXp;
            this.awakening = awakening;
            this.focus = focus;
            this.job = job;
            this.combatArts = combatArts;
        }

        @Override public String toString() {
            return name + (active ? " (Active)" : " (Reserve)");
        }
    }

    static final class ClassInfo {
        final String name;
        final Set<String> bonuses;

        ClassInfo(String name, Set<String> bonuses) {
            this.name = name;
            this.bonuses = bonuses;
        }
    }

    static List<Member> read(ClassLoader loader) throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            long battleAddress = memory.base + OverlaySettings.IN_BATTLE;
            boolean inBattle = memory.read(battleAddress, 4).getInt() != 0;
            List<Member> roster = read(memory, memory.base + GLOBAL_STORAGE_OFFSET, inBattle);
            if ((memory.read(battleAddress, 4).getInt() != 0) != inBattle)
                throw new IOException("Battle state changed while reading the party");
            return roster;
        }
    }

    static List<Member> read(Reader memory, long globalSlot) throws IOException, ReflectiveOperationException {
        return read(memory, globalSlot, false);
    }

    private static List<Member> read(Reader memory, long globalSlot, boolean inBattle) throws IOException, ReflectiveOperationException {
        long global = memory.pointer(globalSlot);
        long plan = memory.pointer(global + 0x28);
        long sheets = memory.pointer(plan + 0x28);
        ByteBuffer descriptors = memory.read(sheets, (AWAKENING + 1) * 64);
        ByteBuffer units = sheet(memory, descriptors, UNIT, 528, UNIT_LIMIT);
        ByteBuffer unions = sheet(memory, descriptors, PARTY_UNION, 88, 8);
        ByteBuffer[] groups = {
            sheet(memory, descriptors, MAGIC, 84, UNIT_LIMIT),
            sheet(memory, descriptors, ITEM, 72, UNIT_LIMIT),
            sheet(memory, descriptors, WEAPON, 72, UNIT_LIMIT),
            sheet(memory, descriptors, STYLE, 84, UNIT_LIMIT)
        };
        ByteBuffer characters = sheet(memory, descriptors, CHARACTER, 128, 1845);
        ByteBuffer words = sheet(memory, descriptors, WORD_CHARACTER, 20, 1389);
        ByteBuffer stringHeader = memory.read(plan + 0x38, 12);
        int stringCount = stringHeader.getInt(8);
        if (stringCount <= 0 || stringCount > 150000) throw new IOException("Invalid name table");
        long strings = stringHeader.getLong(0);

        ByteBuffer awakening = sheet(memory, descriptors, AWAKENING, 8, 33);
        boolean[] eligible = new boolean[UNIT_LIMIT];
        for (int row = 0; row < 33; row++) {
            int id = awakening.getShort(row * 8);
            if (id >= 0 && id < UNIT_LIMIT) eligible[id] = true;
        }
        ByteBuffer usable = sheet(memory, descriptors, 254, USABLE_SKILL_WIDTH, UNIT_LIMIT);
        ByteBuffer actions = sheet(memory, descriptors, 72, ACTION_WIDTH, 2760);
        ByteBuffer actionWords = sheet(memory, descriptors, 29, 20, 2355);
        ByteBuffer categoryGrowth = sheet(memory, descriptors, 272, 108, 32);
        ByteBuffer artStats = sheet(memory, descriptors, 246, ARTS_ROW_WIDTH, ARTS_ROWS);
        ByteBuffer artGrowth = sheet(memory, descriptors, 73, 20, 14);
        ByteBuffer directionGrowth = sheet(memory, descriptors, 70, 76, 1);
        ClassCatalog classes = new ClassCatalog(memory, descriptors, strings, stringCount);
        List<Member> roster = readMembers(memory, units, unions, groups, characters, words, strings, stringCount,
                eligible, usable, actions, actionWords, categoryGrowth, artStats, artGrowth, directionGrowth, classes, inBattle);
        if (memory.pointer(globalSlot) != global || memory.pointer(global + 0x28) != plan
                || memory.pointer(plan + 0x28) != sheets) {
            throw new IOException("Game data changed while reading the party");
        }
        return roster;
    }

    private static List<Member> readMembers(Reader memory, ByteBuffer units, ByteBuffer unions,
            ByteBuffer[] groups, ByteBuffer characters, ByteBuffer words, long strings, int stringCount,
            boolean[] eligible, ByteBuffer usable, ByteBuffer actions, ByteBuffer actionWords,
            ByteBuffer categoryGrowth, ByteBuffer artStats, ByteBuffer artGrowth, ByteBuffer directionGrowth,
            ClassCatalog classes, boolean inBattle)
            throws IOException, ReflectiveOperationException {
        List<Member> roster = new ArrayList<>();
        Map<Integer, String> artLabels = new HashMap<>();
        for (int id = 0; id < UNIT_LIMIT; id++) {
            int unit = id * 528;
            if (units.get(unit + 1) == 0) continue;
            int character = units.getShort(unit + 4) & 0xffff;
            String name = readName(memory, characters, words, strings, stringCount, character);
            int[][] levels = new int[groups.length][];
            String[][] categoryXp = new String[groups.length][];
            for (int group = 0; group < groups.length; group++) {
                int size = LABELS[group].length - 1;
                levels[group] = new int[size];
                categoryXp[group] = new String[size];
                int row = units.getShort(unit + CATEGORY_ROW_FIELDS[group]);
                for (int category = 0; category < size; category++) {
                    levels[group][category] = -1;
                    if (row < 0 || row >= UNIT_LIMIT) continue;
                    int record = (row * size + category) * SKILL_RECORD_SIZE;
                    int level = groups[group].get(record + BASE_LEVEL_OFFSET);
                    levels[group][category] = level;
                    if (level > 0 && level <= categoryGrowth.capacity() / 108) {
                        int xp = groups[group].getInt(record);
                        int threshold = level == categoryGrowth.capacity() / 108 ? -1
                                : categoryGrowth.getInt(level * 108 + CATEGORY_XP_COLUMNS[group] + category * 4);
                        if (xp >= 0) categoryXp[group][category] = xpProgress(xp, threshold);
                    }
                }
            }
            int union = units.get(unit + 8);
            boolean active = union >= 0 && union < 8 && unions.get(union * 88) != 0;
            int battlePcId = units.getShort(unit + BATTLE_PC_ID_OFFSET);
            boolean canAwaken = battlePcId >= 0 && battlePcId < eligible.length && eligible[battlePcId];
            String awakening = !canAwaken ? "—" : units.get(unit + AWAKENED_OFFSET) != 0 ? "Yes" : "No";
            int focusValue = units.get(unit + 418) & 0xff;
            String focus = "Rush".equalsIgnoreCase(name) ? "—"
                    : focusValue == 1 ? "Balance" : focusValue == 2 ? "Combat"
                    : focusValue == 3 ? "Mystic" : "—";
            ClassInfo job = classes.get(units.getShort(unit + CLASS_ID_OFFSET));
            Set<String> combatArts = new LinkedHashSet<>();
            int usableRow = units.getShort(unit + 498);
            for (int slot = 0; usableRow >= 0 && usableRow < UNIT_LIMIT && slot < USABLE_SKILL_SLOTS; slot++) {
                int action = usable.getShort(usableRow * USABLE_SKILL_WIDTH + slot * 2);
                if (action < 0 || action >= actions.capacity() / ACTION_WIDTH) continue;
                int entry = action * ACTION_WIDTH;
                int category = actions.getShort(entry + 44) - 1;
                int rank = actions.get(entry + 20);
                if (category < 0 || category >= 7 || rank < 1 || rank > 5) continue;
                String label = artLabels.get(action);
                if (label == null) {
                    label = readWord(memory, actionWords, strings, stringCount, actions.getShort(entry));
                    if (label.isEmpty()) continue;
                    artLabels.put(action, label);
                }
                int direction = actions.get(entry + 21);
                label += "  ·  Lv. " + rank;
                if (direction >= -2 && direction <= 2) label += "  ·  " + ART_VARIANTS[direction + 2];
                int growthRow = units.getShort(unit + 436 + category * 2);
                int artSlot = actions.get(entry + 46);
                int artCurve = actions.getShort(entry + 42);
                if (growthRow >= 0 && growthRow < ARTS_ROWS && artSlot >= 0 && artSlot < 16
                        && artCurve >= 0 && artCurve < artGrowth.capacity() / 20) {
                    int record = growthRow * ARTS_ROW_WIDTH + artSlot * ART_RECORD_SIZE;
                    int artXp = combinedExperience(artStats.getInt(record),
                            inBattle ? artStats.getInt(record + 4) : 0);
                    int storedRank = artStats.get(record + 8);
                    if (storedRank >= 1 && storedRank <= 5 && artXp >= 0) {
                        int threshold = storedRank == 5 ? -1 : artGrowth.getInt(artCurve * 20 + storedRank * 4);
                        label += "\nArt XP " + artXp + (threshold < 0 ? " · Max rank" : " · " + Math.max(0, threshold - artXp) + " to next")
                                + "\n"
                                + directionProgress(combinedExperience(artStats.getInt(record + 12),
                                        inBattle ? artStats.getInt(record + 16) : 0), directionGrowth);
                    }
                }
                combatArts.add(label);
            }
            roster.add(new Member(id, name, active, levels, categoryXp, awakening, focus, job, combatArts));
        }
        return roster;
    }

    private static final class ClassCatalog {
        private static final int CLASS_WIDTH = 72;
        private static final int IMPRESSION_WIDTH = 132;
        private static final String[] STAT_LABELS = {"HP", "AP", "AP Charge", "Strength", "Intellect", "Speed"};
        private final Reader memory;
        private final long strings;
        private final int stringCount;
        private final ByteBuffer classes;
        private final ByteBuffer classWords;
        private final ByteBuffer impressions;
        private final ByteBuffer impressionWords;
        private final Map<Integer, ClassInfo> cache = new HashMap<>();

        ClassCatalog(Reader memory, ByteBuffer descriptors, long strings, int stringCount)
                throws IOException, ReflectiveOperationException {
            this.memory = memory;
            this.strings = strings;
            this.stringCount = stringCount;
            classes = sheet(memory, descriptors, CLASSES, CLASS_WIDTH, 383);
            classWords = sheet(memory, descriptors, WORD_CLASSES, 20, 382);
            impressions = sheet(memory, descriptors, IMPRESSIONS, IMPRESSION_WIDTH, 1185);
            impressionWords = sheet(memory, descriptors, WORD_IMPRESSIONS, 20, 1181);
        }

        ClassInfo get(int id) throws IOException, ReflectiveOperationException {
            if (id < 0 || id >= classes.capacity() / CLASS_WIDTH) return null;
            ClassInfo result = cache.get(id);
            if (result != null) return result;
            int row = id * CLASS_WIDTH;
            String name = readWord(memory, classWords, strings, stringCount, classes.getShort(row));
            if (name.isEmpty()) name = "Class #" + id;
            Set<String> bonuses = new LinkedHashSet<>();
            for (int slot = 0; slot < 4; slot++) {
                int bonus = classes.getShort(row + 58 + slot * 2);
                if (bonus <= 0 || bonus >= impressions.capacity() / IMPRESSION_WIDTH) continue;
                int effect = bonus * IMPRESSION_WIDTH;
                String title = readWord(memory, impressionWords, strings, stringCount, impressions.getShort(effect));
                if (!title.isEmpty() && !title.equals("None")) {
                    bonuses.add(title);
                    continue;
                }
                for (int stat = 0; stat < STAT_LABELS.length; stat++) {
                    int amount = impressions.get(effect + 4 + stat);
                    if (amount != 0) bonuses.add(STAT_LABELS[stat] + (amount > 0 ? " +" : " ") + amount + "%");
                }
            }
            result = new ClassInfo(name, bonuses);
            cache.put(id, result);
            return result;
        }
    }

    private static String xpProgress(int xp, int threshold) {
        if (threshold < 0) return xp + " XP · Max";
        return xp + " XP · " + Math.max(0, threshold - xp) + " to next";
    }

    private static int combinedExperience(int saved, int pending) {
        long total = (long) saved + pending;
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, total));
    }

    private static String directionProgress(int xp, ByteBuffer thresholds) {
        int nimble = thresholds.getInt(32);
        int swift = thresholds.getInt(28);
        int mighty = thresholds.getInt(40);
        int peerless = thresholds.getInt(44);
        String prefix = "Dir. XP " + (xp > 0 ? "+" : "") + xp;
        if (xp >= peerless) return prefix + " · Peerless (max)";
        if (xp <= swift) return prefix + " · Swift (max)";
        if (xp >= mighty) return prefix + " · " + (peerless - xp) + " to Peerless";
        if (xp <= nimble) return prefix + " · " + (xp - swift) + " to Swift";
        return prefix + " · " + (mighty - xp) + " to Mighty / " + (xp - nimble) + " to Nimble";
    }

    static String readName(Reader memory, ByteBuffer characters, ByteBuffer words,
            long strings, int count, int character) throws IOException, ReflectiveOperationException {
        if (character >= characters.capacity() / 128) return MISSING_NAME_PREFIX + character;
        String name = readWord(memory, words, strings, count, characters.getShort(character * 128));
        return name.isEmpty() ? MISSING_NAME_PREFIX + character : name;
    }

    private static String readWord(Reader memory, ByteBuffer words, long strings, int count, int word)
            throws IOException, ReflectiveOperationException {
        if (word < 0 || word >= words.capacity() / 20) return "";
        int index = words.getInt(word * 20);
        if (index < 0 || index >= count) return "";
        ByteBuffer text = memory.read(strings + index * 16L, 12);
        int length = text.getInt(8);
        if (length < 2 || length > 256 || length % 2 != 0) return "";
        byte[] raw = new byte[length];
        memory.read(text.getLong(0), length).get(raw);
        String value = new String(raw, StandardCharsets.UTF_16LE);
        int start = value.startsWith("\ue01b") && value.length() >= 3 ? 3 : 0;
        int end = value.length();
        for (int i = start; i < value.length(); i++) {
            char code = value.charAt(i);
            if (code == 0 || (code >= 0xe000 && code <= 0xf8ff)) {
                end = i;
                break;
            }
        }
        return value.substring(start, end).trim();
    }

    static ByteBuffer sheet(Reader memory, ByteBuffer descriptors, int index, int width, int count)
            throws IOException, ReflectiveOperationException {
        return memory.read(tableAddress(descriptors, index, width, count), width * count);
    }

    static long tableAddress(ByteBuffer descriptors, int index, int width, int count) throws IOException {
        int descriptor = index * 64;
        if (descriptors.getInt(descriptor + 8) != width || descriptors.getInt(descriptor + 12) != count) {
            throw new IOException("Unexpected game table " + index);
        }
        return descriptors.getLong(descriptor + 0x30);
    }

    static final class Memory implements Reader, AutoCloseable {
        final long base;
        private final Method readBytes;
        private final List<long[]> ranges = new ArrayList<>();
        private RandomAccessFile selfMemory;

        Memory(ClassLoader loader) throws ReflectiveOperationException, IOException {
            Class<?> rms = Class.forName("com.fiveplay.mod.RMS.General", false, loader);
            readBytes = rms.getMethod("GB", String.class, long.class, int.class);
            try (BufferedReader maps = new BufferedReader(new FileReader("/proc/self/maps"))) {
                String line;
                while ((line = maps.readLine()) != null) {
                    int dash = line.indexOf('-');
                    int space = line.indexOf(' ');
                    if (dash <= 0 || space <= dash || line.length() < space + 2
                            || line.charAt(space + 1) != 'r') continue;
                    long start = Long.parseLong(line.substring(0, dash), 16);
                    long end = Long.parseLong(line.substring(dash + 1, space), 16);
                    if (!ranges.isEmpty() && ranges.get(ranges.size() - 1)[1] == start) {
                        ranges.get(ranges.size() - 1)[1] = end;
                    } else {
                        ranges.add(new long[]{start, end});
                    }
                }
            }
            base = readRelative(GLOBAL_RELOCATION, 8).getLong(0) - GLOBAL_STORAGE_OFFSET;
            if ((base & 0xfff) != 0 || !contains(base, 4) || !contains(base + GLOBAL_STORAGE_OFFSET, 8)
                    || readRelative(0, 4).getInt(0) != 0x464c457f) {
                throw new IOException("Game library is not ready");
            }
            try {
                selfMemory = new RandomAccessFile("/proc/self/mem", "r");
            } catch (IOException | SecurityException ignored) {
                // The existing overlay's reader is available on builds that restrict this file.
            }
        }

        private boolean contains(long address, int size) {
            for (long[] range : ranges) {
                if (address >= range[0] && address < range[1] && size <= range[1] - address) return true;
            }
            return false;
        }

        @Override public ByteBuffer read(long address, int size) throws IOException, ReflectiveOperationException {
            // Android can tag heap pointers in the high byte. ARM64 loads
            // accept the tag, but /proc/self/maps and /proc/self/mem use the
            // untagged virtual address.
            address &= 0x00FF_FFFF_FFFF_FFFFL;
            if (size <= 0 || !contains(address, size)) throw new IOException("Game data is not mapped");
            if (selfMemory != null) {
                ByteBuffer data = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
                try {
                    FileChannel channel = selfMemory.getChannel();
                    while (data.hasRemaining()) {
                        if (channel.read(data, address + data.position()) <= 0) {
                            throw new IOException("Incomplete memory read");
                        }
                    }
                    data.flip();
                    return data;
                } catch (IOException error) {
                    close();
                }
            }
            return readRelative(address - base, size);
        }

        private ByteBuffer readRelative(long offset, int size)
                throws IOException, ReflectiveOperationException {
            byte[] value = (byte[]) readBytes.invoke(null, LIBRARY, offset, size);
            if (value == null || value.length != size) throw new IOException("Could not read game data");
            return ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN);
        }

        long plan() throws IOException, ReflectiveOperationException {
            return pointer(pointer(base + GLOBAL_STORAGE_OFFSET) + 0x28);
        }

        @Override public void close() throws IOException {
            if (selfMemory != null) {
                RandomAccessFile file = selfMemory;
                selfMemory = null;
                file.close();
            }
        }
    }
}
