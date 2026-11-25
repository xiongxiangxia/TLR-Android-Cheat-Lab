package tlr.preview;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class EncounterCatalog {
    static final int REGULAR = 0;
    static final int RARE = 1;
    static final int BOSS = 2;
    private static final long SELECTION = 0x7dfef84L;
    static final Option NONE = new Option("None", -1, 0, REGULAR);

    static final class Option {
        final String name;
        final int formation;
        final int count;
        final int category;

        Option(String name, int formation, int count, int category) {
            this.name = name;
            this.formation = formation;
            this.count = count;
            this.category = category;
        }

        @Override public String toString() {
            return name;
        }
    }

    private EncounterCatalog() {}

    static List<Option> read(Context context) throws IOException {
        try (BufferedReader input = new BufferedReader(new InputStreamReader(
                context.getAssets().open("tlr_encounters.tsv"), StandardCharsets.UTF_8))) {
            List<Option> catalog = new ArrayList<>();
            catalog.add(NONE);
            String line;
            while ((line = input.readLine()) != null) {
                String[] fields = line.split("\t", 4);
                if (fields.length != 4 || fields[3].isEmpty()) throw new IOException("Invalid encounter catalog");
                int category = Integer.parseInt(fields[0]);
                int formation = Integer.parseInt(fields[1]);
                int count = Integer.parseInt(fields[2]);
                if (category < REGULAR || category > BOSS || formation < 0 || formation >= 13695
                        || formation % 5 != 0 || count <= 0) throw new IOException("Invalid encounter record");
                catalog.add(new Option(fields[3], formation, count, category));
            }
            return catalog;
        }
    }

    static void apply(OverlaySettings settings, Option option) throws ReflectiveOperationException, IOException {
        settings.writeBytes(SELECTION, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(option.formation + 1).array());
    }

    static int selected(OverlaySettings settings) throws ReflectiveOperationException, IOException {
        return ByteBuffer.wrap(settings.readBytes(SELECTION)).order(ByteOrder.LITTLE_ENDIAN).getInt() - 1;
    }
}
