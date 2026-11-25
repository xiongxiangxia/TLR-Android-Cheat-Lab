package tlr.preview;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

enum GameToggles {
    // The smith's two confirmation paths and shared material debit.
    CRAFTING("craft_without_materials", new long[]{0x58DB67CL, 0x58FEA38L, 0x55FE5E8L},
            new int[]{0x7100073F, 0x7100071F, 0xA9BD57F6},
            new int[]{0x1400002B, 0x1400002B, 0x17FFFEE6}),
    // The battle animation callback's call to Script_ItemDel_ItemSkillUseComponent.
    ITEM_ARTS("keep_item_art_components", new long[]{0x55D5138L}, new int[]{0x94012A8B}, new int[]{0xD503201F}),
    // Use 30 Hz in the engine's frame limiter before it calculates the sleep duration.
    FPS_30("fps_cap_30", new long[]{0x542BA00L}, new int[]{0x1E210C02}, new int[]{0x1E27D002}),
    // Override the legacy viewport scale where the renderer already permits screen percentage.
    RENDER_SCALE_75("render_scale_75", new long[]{0x4EFCAB8L}, new int[]{0x94031DE7}, new int[]{0x1E2D1000});

    final String key;
    private final long[] sites;
    private final byte[][] original;
    private final byte[][] exempt;

    GameToggles(String key, long[] sites, int[] original, int[] exempt) {
        this.key = key;
        this.sites = sites;
        this.original = instructions(original);
        this.exempt = instructions(exempt);
    }

    boolean isEnabled(OverlaySettings memory) throws IOException, ReflectiveOperationException {
        return Arrays.deepEquals(snapshot(memory), exempt);
    }

    void apply(OverlaySettings memory, boolean enabled) throws IOException, ReflectiveOperationException {
        byte[][] previous = snapshot(memory);
        byte[][] next = enabled ? exempt : original;
        try {
            for (int i = 0; i < sites.length; i++) memory.writeBytes(sites[i], next[i]);
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
            for (int i = 0; i < sites.length; i++) {
                try {
                    memory.writeBytes(sites[i], previous[i]);
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError rollback) {
                    failure.addSuppressed(rollback);
                }
            }
            throw failure;
        }
    }

    private byte[][] snapshot(OverlaySettings memory) throws IOException, ReflectiveOperationException {
        byte[][] current = new byte[sites.length][];
        for (int i = 0; i < sites.length; i++) {
            current[i] = memory.readBytes(sites[i]);
            if (!Arrays.equals(current[i], original[i]) && !Arrays.equals(current[i], exempt[i])) {
                throw new IOException("Unexpected instruction at " + Long.toHexString(sites[i]));
            }
        }
        return current;
    }

    private static byte[][] instructions(int[] words) {
        byte[][] encoded = new byte[words.length][];
        for (int i = 0; i < words.length; i++) {
            encoded[i] = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(words[i]).array();
        }
        return encoded;
    }
}
