package tlr.preview;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import tlr.preview.OverlaySettings.Setting;

/** Tabs added to the existing RMS menu. */
public final class ProficiencyPreview {
    private ProficiencyPreview() {}

    private static final int MUTED_TEXT = Color.rgb(183, 195, 214);
    private static final int HELP_TEXT = Color.rgb(169, 169, 169);
    private static final int ACCENT_TEXT = Color.rgb(148, 211, 246);
    private static final int CARD_BACKGROUND = Color.rgb(38, 46, 60);

    public static void attach(LinearLayout menu, ClassLoader rmsLoader) {
        Context context = menu.getContext();
        OverlaySettings settings = new OverlaySettings(
                context.getSharedPreferences("tlr_overlay_settings", Context.MODE_PRIVATE), rmsLoader);
        insertCheatControls(menu, settings, rmsLoader);
        int count = menu.getChildCount();
        View[] original = new View[count];
        int[] visibility = new int[count];
        for (int i = 0; i < count; i++) original[i] = menu.getChildAt(i);

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        Button menuTab = button(context, "Cheats");
        Button proficiencyTab = button(context, "Stats");
        Button enemyTab = button(context, "Enemy");
        Button speedTab = button(context, "Speed");
        Button graphicsTab = button(context, "Graphics");
        tabs.addView(menuTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(proficiencyTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(enemyTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(speedTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(graphicsTab, new LinearLayout.LayoutParams(0, -2, 1));
        menu.addView(tabs, Math.min(1, count), new LinearLayout.LayoutParams(-1, -2));

        ProficiencyPage proficiency = new ProficiencyPage(context, rmsLoader);
        proficiency.setVisibility(View.GONE);
        menu.addView(proficiency, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));

        EnemyPage enemy = new EnemyPage(context, settings);
        enemy.setVisibility(View.GONE);
        menu.addView(enemy, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));
        View speed = buildSpeedPage(context, settings);
        speed.setVisibility(View.GONE);
        menu.addView(speed, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));
        View graphics = buildGraphicsPage(context, settings);
        graphics.setVisibility(View.GONE);
        menu.addView(graphics, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));
        View[] pages = {proficiency, enemy, speed, graphics};
        LinearLayout footer = (LinearLayout) original[original.length - 1];
        Button reset = button(context, "Restore Defaults");
        footer.addView(reset, 0);
        View[] current = {null};
        reset.setOnClickListener(view -> {
            if (current[0] == null) {
                resetCheatSwitches(menu);
            } else {
                resetPage(current[0]);
            }
        });
        proficiencyTab.setOnClickListener(view -> {
            current[0] = proficiency;
            reset.setEnabled(false);
            showPage(original, visibility, pages, 0);
            proficiency.refresh();
        });
        enemyTab.setOnClickListener(view -> {
            current[0] = enemy;
            reset.setEnabled(true);
            showPage(original, visibility, pages, 1);
            enemy.load();
        });
        speedTab.setOnClickListener(view -> {
            current[0] = speed;
            reset.setEnabled(true);
            showPage(original, visibility, pages, 2);
        });
        graphicsTab.setOnClickListener(view -> {
            current[0] = graphics;
            reset.setEnabled(true);
            showPage(original, visibility, pages, 3);
        });
        menuTab.setOnClickListener(view -> {
            current[0] = null;
            reset.setEnabled(true);
            showPage(original, visibility, pages, -1);
        });
    }

    private static void resetPage(View view) {
        if (view instanceof EnemyPage) {
            ((EnemyPage) view).restoreDefaults();
        } else if (view instanceof Button && "tlr-reset".equals(view.getTag())) {
            view.performClick();
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) resetPage(group.getChildAt(i));
        }
    }

    private static void resetCheatSwitches(View view) {
        if (view instanceof Switch) {
            Switch toggle = (Switch) view;
            if (toggle.isShown() && toggle.isChecked()) toggle.performClick();
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) resetCheatSwitches(group.getChildAt(i));
        }
    }

    private static void insertCheatControls(LinearLayout menu, OverlaySettings settings, ClassLoader loader) {
        Context context = menu.getContext();
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        int horizontal = dp(context, 8);
        panel.setPadding(horizontal, 0, horizontal, 0);

        try {
            Class<?> genesis = Class.forName("com.fiveplay.mod.RMS.internal.GenesisRMS", false, loader);
            List<?> rows = (List<?>) genesis.getField("objectItemModMenu").get(null);
            Switch godMode = null;
            Switch highDamage = null;
            for (Object item : rows) {
                if (!(item instanceof Object[])) continue;
                Object[] row = (Object[]) item;
                if (row.length < 3 || !(row[2] instanceof Switch)) continue;
                if (Integer.valueOf(0).equals(row[1])) godMode = (Switch) row[2];
                if (Integer.valueOf(1).equals(row[1])) highDamage = (Switch) row[2];
            }
            if (godMode != null && highDamage != null && godMode.getParent() instanceof LinearLayout
                    && highDamage.getParent() instanceof LinearLayout) {
                LinearLayout godRow = (LinearLayout) godMode.getParent();
                LinearLayout damageRow = (LinearLayout) highDamage.getParent();
                if (godRow.getParent() == damageRow.getParent() && damageRow.getParent() instanceof LinearLayout) {
                    LinearLayout list = (LinearLayout) damageRow.getParent();
                    addOriginalToggle(panel, godMode, "God Mode");
                    addOriginalToggle(panel, highDamage, "High Damage");
                    list.addView(panel, list.indexOfChild(godRow), new LinearLayout.LayoutParams(-1, -2));
                    godRow.setVisibility(View.GONE);
                    damageRow.setVisibility(View.GONE);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            android.util.Log.w("TLRSettings", "Could not replace the original switches", failure);
        }
        if (panel.getParent() == null) {
            menu.addView(panel, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, -2));
        }
        TextView status = help(context, "");
        status.setVisibility(View.GONE);
        addSavedToggle(panel, settings, GameToggles.CRAFTING, "Craft Without Materials", status);
        addSavedToggle(panel, settings, GameToggles.ITEM_ARTS, "Keep Item Art Components", status);
        panel.addView(status);
        new TeleportControls(panel, settings);
    }

    private static final class TeleportControls {
        private static final long MAILBOX = 0x8883260L;
        private static final int COMMAND = 56;
        private static final int CAPTURE = 1;
        private static final int RETURN = 2;
        private static final int CLEAR = 3;
        private final OverlaySettings settings;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Switch capture;
        private final Button restore;
        private final TextView status;
        private final Runnable check = this::check;
        private String saved;
        private int request;
        private int checksRemaining;

        TeleportControls(LinearLayout panel, OverlaySettings settings) {
            this.settings = settings;
            Context context = panel.getContext();
            capture = addCheatSwitch(panel, "Save Position (Test)");
            restore = button(context, "Return to Saved Position");
            restore.setEnabled(false);
            panel.addView(restore, new LinearLayout.LayoutParams(-1, -2));
            status = help(context, "Record a point while exploring. Return waits for the map to load.");
            panel.addView(status);
            capture.setOnClickListener(view -> start(capture.isChecked() ? CAPTURE : CLEAR));
            restore.setOnClickListener(view -> start(RETURN));
        }

        private int read(int offset) throws IOException, ReflectiveOperationException {
            return ByteBuffer.wrap(settings.readBytes(MAILBOX + offset)).order(ByteOrder.LITTLE_ENDIAN).getInt();
        }

        private void writeCommand(int value) throws IOException, ReflectiveOperationException {
            settings.writeBytes(MAILBOX + COMMAND, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array());
        }

        private void start(int action) {
            handler.removeCallbacks(check);
            restore.setEnabled(false);
            try {
                writeCommand(action);
                request = action;
                if (action == CLEAR) {
                    saved = null;
                    status.setText("Saved position cleared.");
                    return;
                }
                checksRemaining = action == CAPTURE ? 20 : 180;
                status.setText(action == CAPTURE ? "Recording position…" : "Returning to " + saved + "…");
                handler.postDelayed(check, 500);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                fail("Could not contact the game to change the saved position.");
            }
        }

        private void check() {
            try {
                if (read(COMMAND) == 0) {
                    if (request == CAPTURE) {
                        if (read(60) != 5) {
                            fail("Could not record. Try again while walking in a town or field.");
                            return;
                        }
                        ByteBuffer map = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
                        for (int offset = 0; offset < 16; offset += 4) map.putInt(read(offset));
                        String name = new String(map.array(), StandardCharsets.UTF_16LE);
                        float x = Float.intBitsToFloat(read(24));
                        float y = Float.intBitsToFloat(read(28));
                        float z = Float.intBitsToFloat(read(32));
                        if (!name.matches("[A-Z0-9]{3}_[A-Z0-9]{4}") || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) {
                            writeCommand(CLEAR);
                            fail("This location is unavailable for return.");
                            return;
                        }
                        saved = String.format(Locale.US, "%s (%.0f, %.0f, %.0f)", name, x, y, z);
                        status.setText("Saved " + saved);
                        restore.setEnabled(capture.isChecked());
                        return;
                    }
                    int phase = read(52);
                    if (phase == 3 || phase == 4) {
                        status.setText(phase == 3 ? "Position restore sent for " + saved : "The game rejected the map change.");
                        restore.setEnabled(capture.isChecked());
                        return;
                    }
                }
                if (--checksRemaining > 0) {
                    handler.postDelayed(check, 500);
                } else {
                    writeCommand(CLEAR);
                    fail("Timed out waiting for the game. Record the position again.");
                }
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                fail("Could not read saved position status.");
            }
        }

        private void fail(String message) {
            saved = null;
            capture.setChecked(false);
            restore.setEnabled(false);
            status.setText(message);
        }
    }

    private static void addOriginalToggle(LinearLayout panel, Switch original, String title) {
        Switch toggle = addCheatSwitch(panel, title);
        toggle.setChecked(original.isChecked());
        // RMS dispatches and saves the option from the original checked-change listener.
        toggle.setOnClickListener(view -> original.setChecked(toggle.isChecked()));
    }

    private static Switch addCheatSwitch(LinearLayout panel, String title) {
        Switch toggle = new Switch(panel.getContext());
        toggle.setText(title);
        toggle.setTextColor(Color.WHITE);
        toggle.setTextSize(13);
        panel.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
        return toggle;
    }

    private static Switch addSavedToggle(LinearLayout panel, OverlaySettings settings, GameToggles patch,
            String title, TextView status) {
        Switch toggle = addCheatSwitch(panel, title);
        try {
            toggle.setChecked(settings.restoreToggle(patch));
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
            status.setText("Could not restore " + title + ".");
            status.setVisibility(View.VISIBLE);
            android.util.Log.w("TLRSettings", "Could not restore " + title, failure);
        }
        toggle.setOnClickListener(view -> {
            boolean enabled = toggle.isChecked();
            try {
                settings.setToggle(patch, enabled);
                status.setVisibility(View.GONE);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                toggle.setChecked(!enabled);
                status.setText("Could not change " + title + ".");
                status.setVisibility(View.VISIBLE);
                android.util.Log.w("TLRSettings", "Could not change " + title, failure);
            }
        });
        return toggle;
    }

    private static View buildGraphicsPage(Context context, OverlaySettings settings) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.rgb(28, 33, 43));
        int padding = dp(context, 8);
        panel.setPadding(padding, padding, padding, padding);
        addGraphicsChoice(panel, settings, Setting.FPS_LIMIT, "Frame Rate Limit", " FPS", new int[]{0, 30, 45, 60, 90, 120});
        addGraphicsChoice(panel, settings, Setting.RENDER_SCALE, "3D Render Scale", "%", new int[]{0, 100, 75, 50});
        addPageNote(panel, "FPS is a cap. Render scale applies to supported 3D scenes. Both settings are saved.");
        return pageScroll(panel);
    }

    private static void addGraphicsChoice(LinearLayout panel, OverlaySettings settings, Setting setting,
            String title, String suffix, int[] values) {
        Context context = panel.getContext();
        panel.addView(heading(context, title));
        Button picker = button(context, "");
        panel.addView(picker, new LinearLayout.LayoutParams(-1, -2));
        TextView status = help(context, "");
        status.setVisibility(View.GONE);
        panel.addView(status);
        String[] names = new String[values.length];
        for (int i = 0; i < values.length; i++) names[i] = values[i] == 0 ? "Game Default" : values[i] + suffix;
        Runnable updateLabel = () -> {
            for (int i = 0; i < values.length; i++) {
                if (values[i] == settings.current(setting)) picker.setText(names[i] + " ▾");
            }
        };
        try {
            settings.restoreGraphics(setting);
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
            status.setText("Could not restore " + title + ".");
            status.setVisibility(View.VISIBLE);
        }
        updateLabel.run();
        IntConsumer apply = value -> {
            try {
                settings.apply(setting, value);
                status.setVisibility(View.GONE);
                updateLabel.run();
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                status.setText("Could not change " + title + ".");
                status.setVisibility(View.VISIBLE);
            }
        };
        ListPopupWindow menu = new ListPopupWindow(context);
        menu.setAnchorView(picker);
        menu.setModal(true);
        menu.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, names));
        picker.setOnClickListener(view -> {
            menu.setWidth(picker.getWidth());
            menu.show();
        });
        menu.setOnItemClickListener((parent, view, position, id) -> {
            menu.dismiss();
            apply.accept(values[position]);
        });
        Button reset = button(context, "Restore Defaults");
        reset.setTag("tlr-reset");
        reset.setVisibility(View.GONE);
        reset.setOnClickListener(view -> apply.accept(0));
        panel.addView(reset);
    }

    private static final class EnemyPage extends LinearLayout {
        private static final int[] NAME_COLORS = {
            Color.rgb(234, 211, 133), Color.rgb(157, 212, 161), Color.rgb(229, 151, 151)
        };
        private final OverlaySettings settings;
        private final Button encounterPicker;
        private final ListPopupWindow suggestions;
        private final TextView status;
        private final LinearLayout multipliers;
        private List<EncounterCatalog.Option> catalog;
        private boolean selectionLoaded;
        private EncounterCatalog.Option applied = EncounterCatalog.NONE;
        private int category = EncounterCatalog.REGULAR;

        EnemyPage(Context context, OverlaySettings settings) {
            super(context);
            this.settings = settings;
            setOrientation(VERTICAL);
            setBackgroundColor(Color.rgb(28, 33, 43));
            int padding = dp(context, 8);
            setPadding(padding, 0, padding, 0);
            LinearLayout header = new LinearLayout(context);
            header.setOrientation(VERTICAL);
            multipliers = new LinearLayout(context);
            multipliers.setOrientation(VERTICAL);
            multipliers.setPadding(padding, padding, padding, padding);
            addEnemySlider(multipliers, settings, Setting.ENEMY_HP, "Enemy HP", 100);
            addEnemySlider(multipliers, settings, Setting.ENEMY_ATTACK, "Enemy Attack Damage", 50);
            multipliers.addView(help(context, "Takes effect from the next battle. Resets to 1.0x on restart."));
            header.addView(multipliers);
            header.addView(heading(context, "Encounter Replacement"));
            LinearLayout tabs = new LinearLayout(context);
            String[] labels = {"Regular Monsters", "Rare Monsters", "Bosses"};
            for (int i = 0; i < labels.length; i++) {
                int selected = i;
                Button button = button(context, labels[i]);
                button.setTextColor(Color.WHITE);
                button.setBackgroundColor(CARD_BACKGROUND);
                tabs.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
                button.setOnClickListener(view -> {
                    category = selected;
                    showCategory();
                });
            }
            header.addView(tabs);
            encounterPicker = button(context, "Select Regular Monster ▾");
            encounterPicker.setTextColor(Color.WHITE);
            encounterPicker.setEnabled(false);
            header.addView(encounterPicker, new LinearLayout.LayoutParams(-1, -2));
            suggestions = new ListPopupWindow(context);
            suggestions.setAnchorView(encounterPicker);
            suggestions.setModal(true);
            suggestions.setBackgroundDrawable(new ColorDrawable(CARD_BACKGROUND));
            encounterPicker.setOnClickListener(view -> {
                suggestions.setWidth(encounterPicker.getWidth());
                suggestions.show();
            });
            status = label(context, "", 12);
            header.addView(status);
            header.addView(help(context, "Select a monster to replace eligible field encounters. Select None to turn it off."));
            addView(pageScroll(header), new LinearLayout.LayoutParams(-1, -1));
            suggestions.setOnItemClickListener((parent, view, position, id) -> {
                Object row = parent.getItemAtPosition(position);
                suggestions.dismiss();
                if (row instanceof EncounterCatalog.Option) applyOption((EncounterCatalog.Option) row);
            });
        }

        void restoreDefaults() {
            resetPage(multipliers);
            applyOption(EncounterCatalog.NONE);
        }

        private static int color(EncounterCatalog.Option option) {
            return option.formation < 0 ? Color.WHITE : NAME_COLORS[option.category];
        }

        private void applyOption(EncounterCatalog.Option option) {
            try {
                if (settings.isInBattle()) {
                    status.setTextColor(MUTED_TEXT);
                    status.setText("Return to the field to change the encounter.");
                    return;
                }
                EncounterCatalog.apply(settings, option);
                selectionLoaded = true;
                applied = option;
                showPickerLabel();
                showStatus();
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                android.util.Log.w("TLREncounter", "Could not apply encounter selection", failure);
                status.setTextColor(MUTED_TEXT);
                status.setText("Could not change the encounter.");
            }
        }

        void load() {
            if (selectionLoaded && catalog != null) return;
            try {
                if (catalog == null) catalog = EncounterCatalog.read(getContext());
                int current = selectionLoaded ? applied.formation : EncounterCatalog.selected(settings);
                for (EncounterCatalog.Option option : catalog) {
                    if (option.formation == current) {
                        applied = option;
                        category = option.category;
                        break;
                    }
                }
                selectionLoaded = true;
                showCategory();
                showStatus();
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                android.util.Log.w("TLREncounter", "Could not open encounters", failure);
                showCategory();
                status.setText("Could not read encounter selection. Reopen this tab to retry.");
            }
        }

        private void showCategory() {
            List<EncounterCatalog.Option> options = new ArrayList<>();
            if (catalog != null) {
                options.add(EncounterCatalog.NONE);
                for (EncounterCatalog.Option option : catalog) {
                    if (option.formation >= 0 && option.category == category) options.add(option);
                }
            }
            suggestions.setAdapter(new ArrayAdapter<EncounterCatalog.Option>(
                    getContext(), android.R.layout.simple_list_item_1, options) {
                @Override public View getView(int position, View convertView, ViewGroup parent) {
                    TextView name = (TextView) super.getView(position, convertView, parent);
                    EncounterCatalog.Option option = getItem(position);
                    name.setTextColor(color(option));
                    name.setTextSize(14);
                    return name;
                }
            });
            encounterPicker.setEnabled(catalog != null);
            showPickerLabel();
        }

        private void showPickerLabel() {
            if (applied.formation >= 0 && applied.category == category) {
                encounterPicker.setText(applied.name + " ▾");
                encounterPicker.setTextColor(color(applied));
                return;
            }
            String[] prompts = {"Select Regular Monster ▾", "Select Rare Monster ▾", "Select Boss ▾"};
            encounterPicker.setText(prompts[category]);
            encounterPicker.setTextColor(Color.WHITE);
        }

        private void showStatus() {
            status.setTextColor(Color.WHITE);
            if (applied.formation < 0) {
                status.setText("Default field encounters");
                return;
            }
            String prefix = "Applied: ";
            SpannableString line = new SpannableString(prefix + applied.name
                    + " (base formation: " + applied.count + " enemies)");
            line.setSpan(new ForegroundColorSpan(color(applied)), prefix.length(), prefix.length() + applied.name.length(), 0);
            status.setText(line);
        }
    }

    private static final class ProficiencyPage extends LinearLayout {
        private final ClassLoader loader;
        private final Spinner selector;
        private final TextView status;
        private final Button refresh;
        private final ScrollView scroll;
        private final ScrollView combatScroll;
        private final LinearLayout body;
        private final LinearLayout details;
        private final LinearLayout combatArts;
        private final TextView awakening;
        private final ScrollView classScroll;
        private final LinearLayout classDetails;

        ProficiencyPage(Context context, ClassLoader loader) {
            super(context);
            this.loader = loader;
            setOrientation(VERTICAL);
            setBackgroundColor(Color.rgb(28, 33, 43));
            int padding = dp(context, 8);
            setPadding(padding, dp(context, 2), padding, padding);

            LinearLayout controls = new LinearLayout(context);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            selector = new Spinner(context, Spinner.MODE_DROPDOWN);
            selector.setContentDescription("Select party member");
            selector.setDropDownWidth(dp(context, 210));
            selector.setEnabled(false);
            refresh = button(context, "Refresh");
            controls.addView(selector, new LinearLayout.LayoutParams(dp(context, 88), -2));
            awakening = label(context, "", 12);
            awakening.setTextColor(ACCENT_TEXT);
            awakening.setSingleLine(true);
            controls.addView(awakening, new LinearLayout.LayoutParams(-2, -2));
            classScroll = new ScrollView(context);
            classScroll.setContentDescription("Class and class bonuses");
            classScroll.setScrollbarFadingEnabled(false);
            classDetails = new LinearLayout(context);
            classDetails.setOrientation(VERTICAL);
            classDetails.setPadding(0, 0, dp(context, 8), 0);
            classScroll.addView(classDetails, new ScrollView.LayoutParams(-1, -2));
            LinearLayout.LayoutParams classColumn = new LinearLayout.LayoutParams(0, dp(context, 40), 1);
            classColumn.leftMargin = dp(context, 18);
            controls.addView(classScroll, classColumn);
            refresh.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams refreshColumn = new LinearLayout.LayoutParams(dp(context, 64), -2);
            refreshColumn.leftMargin = dp(context, 4);
            controls.addView(refresh, refreshColumn);
            addView(controls);
            status = label(context, "", 12);
            addView(status);
            awakening.setVisibility(GONE);

            body = new LinearLayout(context);
            body.setOrientation(HORIZONTAL);
            scroll = new ScrollView(context);
            details = new LinearLayout(context);
            details.setOrientation(HORIZONTAL);
            scroll.addView(details, new ScrollView.LayoutParams(-1, -2));
            body.addView(scroll, new LinearLayout.LayoutParams(0, -1, 2));
            combatScroll = new ScrollView(context);
            combatArts = new LinearLayout(context);
            combatArts.setOrientation(VERTICAL);
            combatArts.setPadding(dp(context, 6), 0, dp(context, 4), 0);
            combatScroll.addView(combatArts, new ScrollView.LayoutParams(-1, -2));
            body.addView(combatScroll, new LinearLayout.LayoutParams(0, -1, 1));
            addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
            body.setVisibility(GONE);

            selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    showMember((GameProficiency.Member) parent.getItemAtPosition(position));
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {
                    details.removeAllViews();
                    combatArts.removeAllViews();
                    awakening.setVisibility(GONE);
                    classDetails.removeAllViews();
                }
            });
            refresh.setOnClickListener(view -> refresh());
        }

        void refresh() {
            if (!refresh.isEnabled()) return;
            Object selected = selector.getSelectedItem();
            int previous = selected instanceof GameProficiency.Member
                    ? ((GameProficiency.Member) selected).id : -1;
            refresh.setEnabled(false);
            selector.setEnabled(false);
            status.setVisibility(VISIBLE);
            status.setText("Loading party…");
            awakening.setVisibility(GONE);
            classDetails.removeAllViews();
            body.setVisibility(GONE);
            new Thread(() -> {
                try {
                    List<GameProficiency.Member> members = GameProficiency.read(loader);
                    post(() -> showMembers(members, previous));
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    android.util.Log.w("TLRProficiency", "Could not read party snapshot", failure);
                    post(() -> {
                        status.setText("Load a save, then tap Refresh.");
                        selector.setAdapter(null);
                        refresh.setEnabled(true);
                    });
                }
            }, "TLR proficiency").start();
        }

        private void showMembers(List<GameProficiency.Member> members, int previous) {
            refresh.setEnabled(true);
            if (members.isEmpty()) {
                selector.setAdapter(null);
                status.setText("No party members found.");
                return;
            }
            selector.setAdapter(spinnerOptions(getContext(), members));
            int index = 0;
            for (int i = 0; i < members.size(); i++) {
                if (members.get(i).id == previous) {
                    index = i;
                    break;
                }
            }
            selector.setSelection(index);
            selector.setEnabled(true);
            status.setVisibility(GONE);
            body.setVisibility(VISIBLE);
            showMember(members.get(index));
        }

        private void showMember(GameProficiency.Member member) {
            awakening.setText("Awakened: " + member.awakening);
            awakening.setVisibility(VISIBLE);
            Context context = getContext();
            classDetails.removeAllViews();
            TextView className = label(context, member.job == null ? "—" : member.job.name, 13);
            className.setGravity(Gravity.CENTER_VERTICAL);
            className.setMaxLines(2);
            className.setEllipsize(TextUtils.TruncateAt.END);
            className.setTypeface(null, Typeface.BOLD);
            classDetails.addView(className, new LinearLayout.LayoutParams(-1, dp(context, 40)));
            if (member.job != null) {
                for (String bonus : member.job.bonuses) {
                    TextView line = label(context, bonus, 12);
                    line.setTextColor(MUTED_TEXT);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    line.setMinHeight(dp(context, 32));
                    classDetails.addView(line, new LinearLayout.LayoutParams(-1, -2));
                }
            }
            classScroll.scrollTo(0, 0);
            classScroll.post(() -> classScroll.scrollTo(0, 0));
            render(details, combatArts, member);
            scroll.scrollTo(0, 0);
            combatScroll.scrollTo(0, 0);
        }
    }

    private static void showPage(View[] original, int[] visibility, View[] pages, int page) {
        boolean originalShown = true;
        for (View item : pages) originalShown &= item.getVisibility() != View.VISIBLE;
        // The first child is the RMS header. The last child contains its Hide button.
        for (int i = 1; i < original.length - 1; i++) {
            if (originalShown && page >= 0) visibility[i] = original[i].getVisibility();
            if (!originalShown || page >= 0) original[i].setVisibility(page < 0 ? visibility[i] : View.GONE);
        }
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(page == i ? View.VISIBLE : View.GONE);
    }

    private static View buildSpeedPage(Context context, OverlaySettings settings) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.rgb(28, 33, 43));
        int padding = dp(context, 8);
        panel.setPadding(padding, padding, padding, padding);
        SpeedSlider battle = new SpeedSlider(panel, settings, Setting.BATTLE_TURBO, "Battle Turbo");
        SpeedSlider field = new SpeedSlider(panel, settings, Setting.FIELD_DASH, "Field Dash");
        Button reset = button(context, "Restore Defaults");
        reset.setTag("tlr-reset");
        reset.setVisibility(View.GONE);
        panel.addView(reset);
        TextView speedStatus = label(context, "", 12);
        panel.addView(speedStatus);
        if (!settings.restoreSpeeds()) {
            speedStatus.setText("Loading saved speeds...");
            Handler handler = new Handler(Looper.getMainLooper());
            handler.postDelayed(() -> {
                speedStatus.setText(settings.restoreSpeeds() ? "" : "Could not restore the saved speeds.");
            }, 1000);
        }
        reset.setOnClickListener(view -> {
            boolean battleReset = battle.update(Setting.BATTLE_TURBO.defaultValue);
            boolean fieldReset = field.update(Setting.FIELD_DASH.defaultValue);
            speedStatus.setText(battleReset && fieldReset ? "Defaults restored." : "Some defaults could not be restored.");
        });
        addPageNote(panel, "Only affects the game's high-speed modes. 1.0x uses the original high-speed rate. Both sliders are saved across restarts.");
        return pageScroll(panel);
    }

    private static final class SpeedSlider {
        private final OverlaySettings settings;
        private final Setting setting;
        private final String name;
        private final TextView value;
        private final SeekBar slider;

        SpeedSlider(LinearLayout panel, OverlaySettings settings, Setting setting, String name) {
            this.settings = settings;
            this.setting = setting;
            this.name = name;
            Context context = panel.getContext();
            int current = settings.current(setting);
            value = label(context, speedLabel(name, current), 14);
            slider = new SeekBar(context);
            slider.setContentDescription(name);
            slider.setMax(8);
            slider.setProgress(current - 2);
            panel.addView(value);
            panel.addView(slider, new LinearLayout.LayoutParams(-1, -2));
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (fromUser) update(progress + 2);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }

        boolean update(int speed) {
            try {
                settings.apply(setting, speed);
                slider.setProgress(speed - 2);
                value.setText(speedLabel(name, speed));
                return true;
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                int current = settings.current(setting);
                slider.setProgress(current - 2);
                value.setText(speedLabel(name, current) + (current == speed ? " (could not save)" : " (could not change)"));
                return false;
            }
        }
    }

    private static String speedLabel(String name, int speed) {
        return String.format(Locale.US, "%s   %.1fx   (%dx original normal speed)", name, speed / 2.0, speed);
    }

    private static void addEnemySlider(LinearLayout panel, OverlaySettings settings, Setting setting,
            String title, int maxTenths) {
        Context context = panel.getContext();
        int current = settings.current(setting);
        TextView multiplier = heading(context, title + "   " + scale(current) + "x");
        TextView status = help(context, "");
        status.setVisibility(View.GONE);
        SeekBar slider = new SeekBar(context);
        slider.setMax(maxTenths - 1);
        slider.setProgress(current - 1);
        slider.setContentDescription(title + " multiplier");
        Button reset = button(context, "Restore Defaults");
        reset.setTag("tlr-reset");
        reset.setVisibility(View.GONE);

        IntConsumer apply = next -> {
            try {
                if (settings.isInBattle()) {
                    status.setText("Return to the field to change the multiplier.");
                    status.setVisibility(View.VISIBLE);
                } else {
                    settings.apply(setting, next);
                    status.setVisibility(View.GONE);
                }
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                status.setText("Could not change the multiplier.");
                status.setVisibility(View.VISIBLE);
            }
            int active = settings.current(setting);
            slider.setProgress(active - 1);
            multiplier.setText(title + "   " + scale(active) + "x");
        };
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) apply.accept(progress + 1);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        reset.setOnClickListener(view -> apply.accept(setting.defaultValue));
        panel.addView(multiplier);
        panel.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(reset);
        panel.addView(status);
    }

    private static String scale(int tenths) {
        return String.format(Locale.US, "%.1f", tenths / 10.0);
    }

    private static void render(LinearLayout details, LinearLayout combatArts, GameProficiency.Member member) {
        details.removeAllViews();
        combatArts.removeAllViews();
        Context context = details.getContext();
        LinearLayout[] columns = {new LinearLayout(context), new LinearLayout(context)};
        for (LinearLayout column : columns) {
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(0, 0, dp(context, 6), 0);
            details.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
        }
        for (int index = 0; index < GameProficiency.LABELS.length; index++) {
            String[] group = GameProficiency.LABELS[index];
            LinearLayout card = addCard(columns[index / 2]);
            card.addView(heading(context, group[0]));
            for (int i = 1; i < group.length; i++) {
                int level = member.levels[index][i - 1];
                LinearLayout row = new LinearLayout(context);
                row.setPadding(0, dp(context, 4), 0, 0);
                row.addView(label(context, group[i], 12), new LinearLayout.LayoutParams(0, -2, 1));
                TextView rank = label(context, level >= 0 ? "Lv. " + level : "—", 12);
                rank.setTextColor(ACCENT_TEXT);
                row.addView(rank);
                card.addView(row, new LinearLayout.LayoutParams(-1, -2));
                String progress = member.categoryXp[index][i - 1];
                if (progress != null) card.addView(secondary(context, progress));
            }
        }
        combatArts.addView(heading(context, "Combat Arts"));
        if (member.combatArts.isEmpty()) combatArts.addView(secondary(context, "—"));
        for (String art : member.combatArts) {
            LinearLayout card = addCard(combatArts);
            String[] lines = art.split("\n", 3);
            card.addView(label(context, lines[0], 12));
            for (int i = 1; i < lines.length; i++) card.addView(secondary(context, lines[i]));
        }
    }

    private static LinearLayout addCard(LinearLayout parent) {
        Context context = parent.getContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(CARD_BACKGROUND);
        int padding = dp(context, 7);
        card.setPadding(padding, padding, padding, padding);
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(-1, -2);
        bounds.setMargins(0, 0, 0, dp(context, 5));
        parent.addView(card, bounds);
        return card;
    }

    private static TextView heading(Context context, String text) {
        TextView heading = label(context, text, 14);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setTextColor(ACCENT_TEXT);
        heading.setPadding(0, 0, 0, dp(context, 4));
        return heading;
    }

    private static TextView secondary(Context context, String text) {
        TextView line = label(context, text, 11);
        line.setTextColor(MUTED_TEXT);
        return line;
    }

    private static TextView help(Context context, String text) {
        TextView note = label(context, text, 11);
        note.setTextColor(HELP_TEXT);
        note.setPadding(dp(context, 2), dp(context, 6), dp(context, 2), dp(context, 2));
        return note;
    }

    private static void addPageNote(LinearLayout panel, String text) {
        Context context = panel.getContext();
        panel.addView(new View(context), new LinearLayout.LayoutParams(-1, 0, 1));
        panel.addView(help(context, text));
    }

    private static ScrollView pageScroll(LinearLayout panel) {
        ScrollView scroll = new ScrollView(panel.getContext());
        scroll.setFillViewport(true);
        scroll.addView(panel, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    private static ArrayAdapter<GameProficiency.Member> spinnerOptions(Context context, List<GameProficiency.Member> options) {
        ArrayAdapter<GameProficiency.Member> adapter = new ArrayAdapter<GameProficiency.Member>(
                context, android.R.layout.simple_spinner_item, options) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView text = (TextView) super.getView(position, convertView, parent);
                text.setText(getItem(position).name);
                text.setTextColor(Color.WHITE);
                text.setTextSize(12);
                text.setSingleLine(true);
                text.setEllipsize(TextUtils.TruncateAt.END);
                return text;
            }

            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView text = (TextView) super.getDropDownView(position, convertView, parent);
                text.setTextSize(12);
                return text;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private static Button button(Context context, String text) {
        Button button = new Button(context);
        button.setText(text);
        button.setTextSize(12);
        return button;
    }

    private static TextView label(Context context, String text, int size) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(Color.WHITE);
        return label;
    }

    private static int dp(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }
}
