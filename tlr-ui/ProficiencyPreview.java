package tlr.preview;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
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
    private static final int[] HP_VALUES = {
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100
    };

    public static void attach(LinearLayout menu, ClassLoader rmsLoader) {
        Context context = menu.getContext();
        OverlaySettings settings = new OverlaySettings(
                context.getSharedPreferences("tlr_overlay_settings", Context.MODE_PRIVATE), rmsLoader);
        menu.addView(buildMaterialControls(context, settings), menu.getChildCount() - 1,
                new LinearLayout.LayoutParams(-1, -2));
        int count = menu.getChildCount();
        View[] original = new View[count];
        int[] visibility = new int[count];
        for (int i = 0; i < count; i++) original[i] = menu.getChildAt(i);

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        Button menuTab = button(context, "Mods");
        Button proficiencyTab = button(context, "Proficiency");
        Button hpTab = button(context, "Enemy HP");
        Button encounterTab = button(context, "Encounters");
        Button speedTab = button(context, "Speed");
        Button graphicsTab = button(context, "Graphics");
        tabs.addView(menuTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(proficiencyTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(hpTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(encounterTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(speedTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(graphicsTab, new LinearLayout.LayoutParams(0, -2, 1));
        menu.addView(tabs, Math.min(1, count), new LinearLayout.LayoutParams(-1, -2));

        ProficiencyPage proficiency = new ProficiencyPage(context, rmsLoader);
        proficiency.setVisibility(View.GONE);
        menu.addView(proficiency, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));

        View hpPage = pageScroll(buildHpPage(context, settings));
        hpPage.setVisibility(View.GONE);
        menu.addView(hpPage, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));
        EncounterPage encounter = new EncounterPage(context, rmsLoader);
        View encounterPage = pageScroll(encounter);
        encounterPage.setVisibility(View.GONE);
        menu.addView(encounterPage, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));
        View speed = buildSpeedPage(context, settings);
        speed.setVisibility(View.GONE);
        menu.addView(speed, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));
        View graphics = buildGraphicsPage(context, settings);
        graphics.setVisibility(View.GONE);
        menu.addView(graphics, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));
        View[] pages = {proficiency, hpPage, encounterPage, speed, graphics};
        proficiencyTab.setOnClickListener(view -> {
            showPage(original, visibility, pages, 0);
            proficiency.refresh();
        });
        hpTab.setOnClickListener(view -> showPage(original, visibility, pages, 1));
        encounterTab.setOnClickListener(view -> {
            showPage(original, visibility, pages, 2);
            encounter.load();
        });
        speedTab.setOnClickListener(view -> showPage(original, visibility, pages, 3));
        graphicsTab.setOnClickListener(view -> showPage(original, visibility, pages, 4));
        menuTab.setOnClickListener(view -> showPage(original, visibility, pages, -1));
    }

    private static View buildMaterialControls(Context context, OverlaySettings settings) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(CARD_BACKGROUND);
        int horizontal = dp(context, 8);
        panel.setPadding(horizontal, 0, horizontal, dp(context, 4));
        TextView status = help(context, "");
        status.setVisibility(View.GONE);
        addSavedToggle(panel, settings, GameToggles.CRAFTING, "Craft Without Materials", status);
        addSavedToggle(panel, settings, GameToggles.ITEM_ARTS, "Keep Item Art Components", status);
        panel.addView(status);
        panel.addView(help(context, "Crafting still requires gold and unlocked recipes. Battle Item Arts still require components to use. Both switches are saved."));
        return panel;
    }

    private static void addSavedToggle(LinearLayout panel, OverlaySettings settings, GameToggles patch,
            String title, TextView status) {
        Switch toggle = new Switch(panel.getContext());
        toggle.setText(title);
        toggle.setTextColor(Color.WHITE);
        toggle.setTextSize(13);
        panel.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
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
    }

    private static View buildGraphicsPage(Context context, OverlaySettings settings) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.rgb(28, 33, 43));
        int padding = dp(context, 8);
        panel.setPadding(padding, padding, padding, padding);
        TextView status = help(context, "");
        status.setVisibility(View.GONE);
        addSavedToggle(panel, settings, GameToggles.FPS_30, "Limit to 30 FPS", status);
        panel.addView(status);
        addPageNote(panel, "Limits the engine to 30 FPS. Turning it off restores the game's original frame limit. This setting is saved.");
        return pageScroll(panel);
    }

    private static final class EncounterPage extends LinearLayout {
        private final ClassLoader loader;
        private final Spinner category;
        private final Spinner selector;
        private final TextView status;
        private final Button reset;
        private boolean loading;
        private List<EncounterCatalog.Option> catalog;
        private EncounterCatalog.Option applied;

        EncounterPage(Context context, ClassLoader loader) {
            super(context);
            this.loader = loader;
            setOrientation(VERTICAL);
            setBackgroundColor(Color.rgb(28, 33, 43));
            int padding = dp(context, 8);
            setPadding(padding, padding, padding, padding);
            category = new Spinner(context, Spinner.MODE_DROPDOWN);
            category.setContentDescription("Encounter category");
            category.setAdapter(spinnerOptions(context, Arrays.asList("Regular Monsters", "Rare Monsters", "Bosses")));
            category.setEnabled(false);
            addView(category, new LinearLayout.LayoutParams(-1, -2));
            category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (category.isEnabled()) showCategory();
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {}
            });
            selector = new Spinner(context, Spinner.MODE_DROPDOWN);
            selector.setContentDescription("Select encounter");
            selector.setEnabled(false);
            addView(selector, new LinearLayout.LayoutParams(-1, -2));
            status = label(context, "", 12);
            addView(status);
            reset = button(context, "Restore Defaults");
            reset.setEnabled(false);
            addView(reset);
            reset.setOnClickListener(view -> {
                if (applyOption(catalog.get(0))) {
                    category.setSelection(EncounterCatalog.REGULAR);
                    showCategory();
                }
            });
            selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (!selector.isEnabled()) return;
                    EncounterCatalog.Option option = (EncounterCatalog.Option) parent.getItemAtPosition(position);
                    if (option == applied) return;
                    if (!applyOption(option)) showCategory();
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {}
            });
            addPageNote(this, "Field encounters use the selected monster's original formation and enemy count. Select None to turn it off.");
        }

        private boolean applyOption(EncounterCatalog.Option option) {
            try {
                EncounterCatalog.apply(loader, option);
                applied = option;
                showStatus(option);
                return true;
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                android.util.Log.w("TLREncounter", "Could not apply encounter selection", failure);
                status.setText("Could not change the encounter.");
                return false;
            }
        }

        void load() {
            if (loading || selector.getAdapter() != null) return;
            loading = true;
            status.setText("Loading encounters…");
            new Thread(() -> {
                try {
                    List<EncounterCatalog.Option> options = EncounterCatalog.read(loader);
                    int current = EncounterCatalog.selected(loader);
                    post(() -> showOptions(options, current));
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    android.util.Log.w("TLREncounter", "Could not read encounter catalog", failure);
                    post(() -> {
                        loading = false;
                        status.setText("Load a save, then reopen this tab.");
                    });
                }
            }, "TLR encounter catalog").start();
        }

        private void showOptions(List<EncounterCatalog.Option> options, int current) {
            loading = false;
            catalog = options;
            applied = options.get(0);
            for (EncounterCatalog.Option option : options) {
                if (option.formation == current) {
                    applied = option;
                    break;
                }
            }
            category.setSelection(applied.category);
            category.setEnabled(true);
            showCategory();
            reset.setEnabled(true);
            showStatus(applied);
        }

        private void showCategory() {
            int selectedCategory = category.getSelectedItemPosition();
            List<EncounterCatalog.Option> options = new ArrayList<>();
            options.add(catalog.get(0));
            if (applied.formation >= 0 && applied.category != selectedCategory) options.add(applied);
            for (EncounterCatalog.Option option : catalog) {
                if (option.formation >= 0 && option.category == selectedCategory) options.add(option);
            }
            selector.setEnabled(false);
            selector.setAdapter(spinnerOptions(getContext(), options));
            selector.setSelection(options.indexOf(applied));
            selector.setEnabled(true);
        }

        private void showStatus(EncounterCatalog.Option option) {
            status.setText(option.formation < 0 ? "Default field encounters"
                    : "Applied: " + option.name + " (base formation: " + option.count + " enemies)");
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

        ProficiencyPage(Context context, ClassLoader loader) {
            super(context);
            this.loader = loader;
            setOrientation(VERTICAL);
            setBackgroundColor(Color.rgb(28, 33, 43));
            int padding = dp(context, 8);
            setPadding(padding, padding, padding, padding);

            LinearLayout controls = new LinearLayout(context);
            selector = new Spinner(context, Spinner.MODE_DROPDOWN);
            selector.setContentDescription("Select party member");
            selector.setEnabled(false);
            refresh = button(context, "Refresh");
            controls.addView(selector, new LinearLayout.LayoutParams(0, -2, 1));
            controls.addView(refresh, new LinearLayout.LayoutParams(-2, -2));
            addView(controls);
            status = label(context, "", 12);
            addView(status);
            awakening = label(context, "", 12);
            awakening.setTextColor(ACCENT_TEXT);
            awakening.setPadding(dp(context, 4), 0, 0, dp(context, 6));
            awakening.setVisibility(GONE);
            addView(awakening);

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
            addView(help(context, "Art XP raises an art's rank. Positive Direction XP leads to Mighty and Peerless. Negative Direction XP leads to Nimble and Swift. Awakened: — means the character cannot awaken."));

            selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    showMember((GameProficiency.Member) parent.getItemAtPosition(position));
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {
                    details.removeAllViews();
                    combatArts.removeAllViews();
                    awakening.setVisibility(GONE);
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

    private static LinearLayout buildHpPage(Context context, OverlaySettings settings) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.rgb(28, 33, 43));
        int padding = dp(context, 10);
        panel.setPadding(padding, padding, padding, padding);

        int current = settings.current(Setting.ENEMY_HP);
        TextView multiplier = label(context, "Next battle: " + scale(current) + "x", 14);
        TextView status = label(context, "", 12);
        SeekBar slider = new SeekBar(context);
        slider.setMax(HP_VALUES.length - 1);
        slider.setProgress(Arrays.binarySearch(HP_VALUES, current));
        slider.setContentDescription("Enemy HP multiplier");
        Button reset = button(context, "Restore Defaults");

        IntConsumer applyHp = next -> {
            try {
                if (settings.isInBattle()) {
                    status.setText("Return to the field to change enemy HP.");
                } else {
                    settings.apply(Setting.ENEMY_HP, next);
                    status.setText("Set for the next battle.");
                }
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                status.setText("Could not change the multiplier.");
            }
            int active = settings.current(Setting.ENEMY_HP);
            slider.setProgress(Arrays.binarySearch(HP_VALUES, active));
            multiplier.setText("Next battle: " + scale(active) + "x");
        };
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) applyHp.accept(HP_VALUES[progress]);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        reset.setOnClickListener(view -> applyHp.accept(Setting.ENEMY_HP.defaultValue));
        panel.addView(multiplier);
        panel.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(reset);
        panel.addView(status);
        addPageNote(panel, "Adjust outside battle. Takes effect starting with the next battle. Resets to 1.0x when the game restarts.");
        return panel;
    }

    private static String scale(int tenths) {
        return tenths < 10 ? "0." + tenths : String.valueOf(tenths / 10);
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
        LinearLayout job = addCard(columns[0]);
        job.addView(heading(context, "Class"));
        job.addView(label(context, member.job == null ? "—" : member.job.name, 13));
        if (member.job != null) {
            for (String bonus : member.job.bonuses) job.addView(secondary(context, bonus));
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

    private static <T> ArrayAdapter<T> spinnerOptions(Context context, List<T> options) {
        ArrayAdapter<T> adapter = new ArrayAdapter<T>(context, android.R.layout.simple_spinner_item, options) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView text = (TextView) super.getView(position, convertView, parent);
                text.setTextColor(Color.WHITE);
                text.setTextSize(12);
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
