package tlr.preview;

import android.content.SharedPreferences;
import android.util.Log;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.EnumMap;

/** Persists speeds and keeps the enemy multipliers in game memory for this run. */
final class OverlaySettings {
    static final long IN_BATTLE = 0x857DBE4L;
    private static final String UE4 = "libUE4.so";

    enum Setting {
        BATTLE_TURBO("battle_turbo_tenths", 0x7DFEF70L, 10),
        FIELD_DASH("field_dash_tenths", 0x7DFEF74L, 10),
        GAME_SPEED("game_speed_tenths", 0x7DFFF00L, 10),
        ENEMY_HP(null, 0x7DFEF80L, 10),
        ENEMY_ATTACK(null, 0x7DFF000L, 10),
        FPS_LIMIT("fps_limit", 0x7DFF200L, 0),
        RENDER_SCALE("render_scale", 0x7DFF204L, 0);

        final String key;
        final long offset;
        final int defaultValue;

        Setting(String key, long offset, int defaultValue) {
            this.key = key;
            this.offset = offset;
            this.defaultValue = defaultValue;
        }

        boolean accepts(int value) {
            if (this == ENEMY_HP) return value >= 1 && value <= 100;
            if (this == ENEMY_ATTACK) return value >= 1 && value <= 50;
            if (this == FPS_LIMIT) return value == 0 || (value >= 30 && value <= 120 && value % 5 == 0);
            if (this == RENDER_SCALE) return value == 0 || (value >= 30 && value <= 100 && value % 5 == 0);
            return value >= 10 && value <= 50;
        }

        byte[] encode(int value) {
            ByteBuffer bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);
            if (key == null) bytes.putInt(value);
            else if (this == RENDER_SCALE) bytes.putFloat(value / 100f);
            else if (this == GAME_SPEED) bytes.putFloat(value / 10f);
            else if (this == BATTLE_TURBO || this == FIELD_DASH) bytes.putFloat(value / 5f);
            else bytes.putFloat(value);
            return bytes.array();
        }
    }

    private final SharedPreferences preferences;
    private final ClassLoader loader;
    private final EnumMap<Setting, Integer> values = new EnumMap<>(Setting.class);
    private Method read;
    private Method write;
    OverlaySettings(SharedPreferences preferences, ClassLoader loader) {
        this.preferences = preferences;
        this.loader = loader;
        for (Setting setting : Setting.values()) {
            int value = setting.defaultValue;
            try {
                // Read pending enemy values again if the menu reattaches in the same process.
                if (setting == Setting.FPS_LIMIT && preferences.getBoolean("fps_cap_30", false)) value = 30;
                if (setting == Setting.RENDER_SCALE && preferences.getBoolean("render_scale_75", false)) value = 75;
                if (setting == Setting.BATTLE_TURBO || setting == Setting.FIELD_DASH || setting == Setting.GAME_SPEED) {
                    String previousKey = setting.key.substring(0, setting.key.length() - "_tenths".length());
                    int previous = preferences.getInt(previousKey, 2);
                    if (previous >= 2 && previous <= 10) value = previous * 5;
                }
                int selected = setting.key == null
                        ? ByteBuffer.wrap(readBytes(setting.offset)).order(ByteOrder.LITTLE_ENDIAN).getInt()
                        : preferences.getInt(setting.key, value);
                if (setting.accepts(selected)) value = selected;
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                Log.w("TLRSettings", "Could not read " + setting, failure);
            }
            values.put(setting, value);
        }
    }

    boolean restoreSpeeds() {
        boolean restored = true;
        for (Setting setting : Setting.values()) {
            if (setting != Setting.BATTLE_TURBO && setting != Setting.FIELD_DASH && setting != Setting.GAME_SPEED) continue;
            try {
                writeVerified(setting, current(setting));
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                Log.w("TLRSettings", "Could not restore " + setting, failure);
                restored = false;
            }
        }
        return restored;
    }

    int current(Setting setting) {
        return values.get(setting);
    }

    boolean isInBattle() throws IOException, ReflectiveOperationException {
        return !Arrays.equals(readBytes(IN_BATTLE), new byte[4]);
    }

    void apply(Setting setting, int value) throws IOException, ReflectiveOperationException {
        if (!setting.accepts(value)) throw new IllegalArgumentException("Invalid " + setting);
        writeVerified(setting, value);
        if (setting.key != null && !preferences.edit().putInt(setting.key, value).commit()) {
            writeVerified(setting, current(setting));
            throw new IOException("Could not save " + setting);
        }
        values.put(setting, value);
    }

    void restoreGraphics(Setting setting) throws IOException, ReflectiveOperationException {
        writeVerified(setting, current(setting));
    }

    boolean restoreToggle(GameToggles toggle) throws IOException, ReflectiveOperationException {
        boolean enabled = preferences.getBoolean(toggle.key, false);
        toggle.apply(this, enabled);
        return enabled;
    }

    void setToggle(GameToggles toggle, boolean enabled) throws IOException, ReflectiveOperationException {
        boolean previous = toggle.isEnabled(this);
        toggle.apply(this, enabled);
        if (!preferences.edit().putBoolean(toggle.key, enabled).commit()) {
            toggle.apply(this, previous);
            throw new IOException("Could not save " + toggle.key);
        }
    }

    private void writeVerified(Setting setting, int value) throws IOException, ReflectiveOperationException {
        writeBytes(setting.offset, setting.encode(value));
    }

    void writeBytes(long offset, byte[] bytes) throws IOException, ReflectiveOperationException {
        if (Arrays.equals(bytes, readBytes(offset))) return;
        write.invoke(null, UE4, offset, bytes);
        if (!Arrays.equals(bytes, readBytes(offset))) throw new IOException("Could not verify game memory write");
    }

    byte[] readBytes(long offset) throws IOException, ReflectiveOperationException {
        if (read == null) {
            Class<?> rms = Class.forName("com.fiveplay.mod.RMS.General", false, loader);
            write = rms.getMethod("PD", String.class, long.class, byte[].class);
            read = rms.getMethod("GB", String.class, long.class, int.class);
        }
        byte[] bytes = (byte[]) read.invoke(null, UE4, offset, 4);
        if (bytes == null || bytes.length != 4) throw new IOException("Game memory is unavailable");
        return bytes;
    }
}
