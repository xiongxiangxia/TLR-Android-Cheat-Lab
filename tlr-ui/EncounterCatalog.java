package tlr.preview;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class EncounterCatalog {
    static final int REGULAR = 0;
    static final int RARE = 1;
    static final int BOSS = 2;
    private static final String LIBRARY = "libUE4.so";
    private static final long SELECTION = 0x7dfef84L;
    private static final int FORMATION_WIDTH = 48;
    private static final int FORMATION_ROWS = 13695;
    private static final int MONSTER_WIDTH = 208;
    private static final int MONSTER_ROWS = 2344;

    static final class Option {
        final String name;
        final int formation;
        final int count;
        final int category;
        private final int priority;

        Option(String name, int formation, int count, int priority, int category) {
            this.name = name;
            this.formation = formation;
            this.count = count;
            this.priority = priority;
            this.category = category;
        }

        @Override public String toString() {
            return name;
        }
    }

    private EncounterCatalog() {}

    static List<Option> read(ClassLoader loader) throws IOException, ReflectiveOperationException {
        try (GameProficiency.Memory memory = new GameProficiency.Memory(loader)) {
            long plan = memory.plan();
            long sheetAddress = memory.pointer(plan + 0x28);
            ByteBuffer descriptors = memory.read(sheetAddress, 320 * 64);
            ByteBuffer formations = GameProficiency.sheet(memory, descriptors, 123, FORMATION_WIDTH, FORMATION_ROWS);
            ByteBuffer monsters = GameProficiency.sheet(memory, descriptors, 259, MONSTER_WIDTH, MONSTER_ROWS);
            ByteBuffer characters = GameProficiency.sheet(memory, descriptors, 262, 128, 1845);
            ByteBuffer words = GameProficiency.sheet(memory, descriptors, 36, 20, 1389);
            ByteBuffer stringHeader = memory.read(plan + 0x38, 12);
            int stringCount = stringHeader.getInt(8);
            if (stringCount <= 0 || stringCount > 150000) throw new IOException("Invalid name table");
            long strings = stringHeader.getLong(0);

            String[] names = new String[MONSTER_ROWS];
            Map<Integer, String> characterNames = new HashMap<>();
            for (int id = 0; id < MONSTER_ROWS; id++) {
                int character = monsters.getShort(id * MONSTER_WIDTH);
                if (character < 0 || character >= 1845) continue;
                String name = characterNames.get(character);
                if (name == null) {
                    name = GameProficiency.readName(memory, characters, words, strings, stringCount, character);
                    characterNames.put(character, name);
                }
                if (!name.startsWith(GameProficiency.MISSING_NAME_PREFIX) && !name.equals("Dummy")) names[id] = name;
            }
            if (memory.plan() != plan || memory.pointer(plan + 0x28) != sheetAddress) {
                throw new IOException("Game data changed while reading encounters");
            }
            return options(formations, monsters, names);
        }
    }

    static List<Option> options(ByteBuffer formations, ByteBuffer monsters, String[] names) {
        Map<String, Option> options = new HashMap<>();
        for (int start = 0; start < FORMATION_ROWS; start += 5) {
            int slots = (formations.get(start * FORMATION_WIDTH + 2) & 0xff) / 5 * 5;
            if (slots == 0 || start + slots > FORMATION_ROWS) continue;
            int count = 0;
            for (int slot = 0; slot < slots; slot++) {
                if (member(formations, start, slot, 0) >= 0) count++;
            }
            for (int slot = 0; slot < slots; slot++) {
                int id = member(formations, start, slot, 0);
                if (id < 0 || id >= names.length || names[id] == null) continue;
                String name = names[id];
                if (!presentAtAllRanks(formations, names, start, slots, name)) continue;
                int monster = id * MONSTER_WIDTH;
                int hp = monsters.getInt(monster + 12);
                // Prefer actual combat rows over naming templates, then a solo encounter when available.
                int priority = (hp > 1 ? 4096 : 0) - count * 10 + (slot == 0 ? 1 : 0);
                Option current = options.get(name);
                if (current == null || priority > current.priority) {
                    int category = monsters.get(monster + 5) != 0 ? BOSS
                            : monsters.get(monster + 4) != 0 ? RARE : REGULAR;
                    // Some mobile boss variants use the rare flag and a boss-specific music cue.
                    int encounter = start * FORMATION_WIDTH;
                    int music = formations.get(encounter + 7);
                    if (category == RARE && formations.get(encounter + 6) != 0
                            && (music == 5 || music == -1)) {
                        category = BOSS;
                    }
                    options.put(name, new Option(name, start, count, priority, category));
                }
            }
        }
        List<Option> sorted = new ArrayList<>(options.values());
        Collator collator = Collator.getInstance();
        sorted.sort((left, right) -> collator.compare(left.name, right.name));
        sorted.add(0, new Option("None", -1, 0, 0, REGULAR));
        return sorted;
    }

    private static boolean presentAtAllRanks(ByteBuffer formations, String[] names,
            int start, int slots, String name) {
        for (int rank = 1; rank <= 2; rank++) {
            boolean populated = false;
            boolean present = false;
            for (int slot = 0; slot < slots; slot++) {
                int id = member(formations, start, slot, rank);
                if (id < 0 || id >= names.length) continue;
                populated = true;
                if (name.equals(names[id])) present = true;
            }
            if (populated && !present) return false;
        }
        return true;
    }

    private static int member(ByteBuffer formations, int start, int slot, int tier) {
        return formations.getShort((start + slot) * FORMATION_WIDTH + 26 + tier * 6);
    }

    static void apply(ClassLoader loader, Option option) throws ReflectiveOperationException, IOException {
        Class<?> rms = Class.forName("com.fiveplay.mod.RMS.General", false, loader);
        Method write = rms.getMethod("PD", String.class, long.class, byte[].class);
        Method read = rms.getMethod("GB", String.class, long.class, int.class);
        byte[] value = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(option.formation + 1).array();
        write.invoke(null, LIBRARY, SELECTION, value);
        if (!Arrays.equals(value, (byte[]) read.invoke(null, LIBRARY, SELECTION, value.length))) {
            throw new IOException("Could not verify selected encounter");
        }
    }

    static int selected(ClassLoader loader) throws ReflectiveOperationException, IOException {
        Class<?> rms = Class.forName("com.fiveplay.mod.RMS.General", false, loader);
        Method read = rms.getMethod("GB", String.class, long.class, int.class);
        byte[] value = (byte[]) read.invoke(null, LIBRARY, SELECTION, 4);
        if (value == null || value.length != 4) throw new IOException("Could not verify encounter settings");
        return ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN).getInt(0) - 1;
    }
}
