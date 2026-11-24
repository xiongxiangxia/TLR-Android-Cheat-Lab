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
import java.util.List;

final class GameProficiency {
    private static final String LIBRARY = "libUE4.so";
    private static final long GLOBAL_RELOCATION = 0x8501fb0L;
    private static final long GLOBAL_STORAGE_OFFSET = 0x8828868L;
    private static final int UNIT_LIMIT = 404;
    private static final int WORD_CHARACTER = 36;
    private static final int PARTY_UNION = 237;
    private static final int UNIT = 245;
    private static final int WEAPON = 248;
    private static final int STYLE = 249;
    private static final int ITEM = 251;
    private static final int MAGIC = 253;
    private static final int CHARACTER = 262;

    static final String[][] LABELS = {
        {"法术", "突击", "狙击", "工作", "救助", "战术", "战略", "禁忌"},
        {"道具技能", "草药", "药水", "膏药", "炸药", "魔片", "陷阱"},
        {"武器类别", "剑", "刀", "斧", "锤", "枪", "杖"},
        {"持法", "单手持", "单手武器双手持", "两手两刀", "双手武器", "四手四刀", "四手双持（单手武器）", "四手双持（双手武器）"}
    };

    private GameProficiency() {}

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

        Member(int id, String name, boolean active, int[][] levels) {
            this.id = id;
            this.name = name;
            this.active = active;
            this.levels = levels;
        }

        @Override public String toString() {
            return name + (active ? "（出战）" : "（板凳）");
        }
    }

    static List<Member> read(ClassLoader loader) throws IOException, ReflectiveOperationException {
        try (Memory memory = new Memory(loader)) {
            return read(memory, memory.base + GLOBAL_STORAGE_OFFSET);
        }
    }

    static List<Member> read(Reader memory, long globalSlot) throws IOException, ReflectiveOperationException {
        long global = memory.pointer(globalSlot);
        long plan = memory.pointer(global + 0x28);
        long sheets = memory.pointer(plan + 0x28);
        ByteBuffer descriptors = memory.read(sheets, (CHARACTER + 1) * 64);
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

        List<Member> roster = readMembers(memory, units, unions, groups, characters, words, strings, stringCount);
        if (memory.pointer(globalSlot) != global || memory.pointer(global + 0x28) != plan
                || memory.pointer(plan + 0x28) != sheets) {
            throw new IOException("Game data changed while reading the party");
        }
        return roster;
    }

    private static List<Member> readMembers(Reader memory, ByteBuffer units, ByteBuffer unions,
            ByteBuffer[] groups, ByteBuffer characters, ByteBuffer words, long strings, int stringCount)
            throws IOException, ReflectiveOperationException {
        List<Member> roster = new ArrayList<>();
        for (int id = 0; id < UNIT_LIMIT; id++) {
            int unit = id * 528;
            if (units.get(unit + 1) == 0) continue;
            int character = units.getShort(unit + 4) & 0xffff;
            String name = readName(memory, characters, words, strings, stringCount, character);
            int[][] levels = new int[groups.length][];
            for (int group = 0; group < groups.length; group++) {
                int size = LABELS[group].length - 1;
                levels[group] = new int[size];
                for (int category = 0; category < size; category++) {
                    levels[group][category] = groups[group].get((id * size + category) * 12 + 9);
                }
            }
            int union = units.get(unit + 8);
            boolean active = union >= 0 && union < 8 && unions.get(union * 88) != 0;
            roster.add(new Member(id, name, active, levels));
        }
        return roster;
    }

    static String readName(Reader memory, ByteBuffer characters, ByteBuffer words,
            long strings, int count, int character) throws IOException, ReflectiveOperationException {
        if (character >= characters.capacity() / 128) return "角色 #" + character;
        int word = characters.getShort(character * 128);
        if (word < 0 || word >= words.capacity() / 20) return "角色 #" + character;
        int index = words.getInt(word * 20);
        if (index < 0 || index >= count) return "角色 #" + character;
        ByteBuffer text = memory.read(strings + index * 16L, 12);
        int length = text.getInt(8);
        if (length < 2 || length > 256 || length % 2 != 0) return "角色 #" + character;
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
        String name = value.substring(start, end).trim();
        return name.isEmpty() ? "角色 #" + character : name;
    }

    static ByteBuffer sheet(Reader memory, ByteBuffer descriptors, int index, int width, int count)
            throws IOException, ReflectiveOperationException {
        int descriptor = index * 64;
        if (descriptors.getInt(descriptor + 8) != width || descriptors.getInt(descriptor + 12) != count) {
            throw new IOException("Unexpected game table " + index);
        }
        return memory.read(descriptors.getLong(descriptor + 0x30), width * count);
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
