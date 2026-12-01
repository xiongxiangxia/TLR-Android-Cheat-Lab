package tlr.preview;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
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
import java.util.EnumMap;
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
    private static final String REQUEST_MODE_CONTROL = "tlr-equipment-request-mode";

    public static void attach(LinearLayout menu, ClassLoader rmsLoader) {
        Context context = menu.getContext();
        android.graphics.drawable.Drawable menuBackground = menu.getBackground();
        OverlaySettings settings = new OverlaySettings(
                context.getSharedPreferences("tlr_overlay_settings", Context.MODE_PRIVATE), rmsLoader);
        LinearLayout cheatControls = insertCheatControls(menu, settings, rmsLoader);
        int count = menu.getChildCount();
        View[] original = new View[count];
        int[] visibility = new int[count];
        for (int i = 0; i < count; i++) original[i] = menu.getChildAt(i);
        for (int i = 1; i < count - 1; i++) {
            if (original[i].getClass() == View.class) original[i].setVisibility(View.GONE);
        }
        if (count > 3) original[2].setBackgroundColor(Color.rgb(28, 33, 43));

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        Button menuTab = button(context, "Cheats");
        Button proficiencyTab = button(context, "Stats");
        Button enemyTab = button(context, "Enemy");
        Button speedTab = button(context, "Speed");
        Button graphicsTab = button(context, "Graphics");
        tabs.addView(menuTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(proficiencyTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(graphicsTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(speedTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(enemyTab, new LinearLayout.LayoutParams(0, -2, 1));
        menu.addView(tabs, Math.min(1, count), new LinearLayout.LayoutParams(-1, -2));

        ProficiencyPage proficiency = new ProficiencyPage(context, rmsLoader);
        proficiency.setVisibility(View.GONE);
        menu.addView(proficiency, menu.getChildCount() - 1, new LinearLayout.LayoutParams(-1, 0, 1));

        EnemyPage enemy = new EnemyPage(context, settings, rmsLoader);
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
        for (int i = 0; i < footer.getChildCount(); i++) footer.getChildAt(i).setVisibility(View.GONE);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 3));
        Button reset = footerButton(context, "Reset", Color.WHITE, Color.rgb(205, 100, 85));
        Button quickSave = footerButton(context, "Quick Save", Color.WHITE, Color.rgb(64, 144, 97));
        Button title = footerButton(context, "Return to Title", Color.WHITE, Color.rgb(205, 100, 85));
        Button quickLoad = footerButton(context, "Quick Load", Color.WHITE, Color.rgb(64, 144, 97));
        Button hide = footerButton(context, "Hide", Color.WHITE, Color.rgb(56, 140, 195));
        quickSave.setSingleLine(true);
        quickLoad.setSingleLine(true);
        footer.addView(hide, new LinearLayout.LayoutParams(-2, dp(context, 36)));
        footer.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
        footer.addView(reset, new LinearLayout.LayoutParams(-2, dp(context, 36)));
        footer.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
        footer.addView(title, new LinearLayout.LayoutParams(-2, dp(context, 36)));
        footer.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
        footer.addView(quickSave, new LinearLayout.LayoutParams(-2, dp(context, 36)));
        footer.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
        footer.addView(quickLoad, new LinearLayout.LayoutParams(-2, dp(context, 36)));
        hide.setOnClickListener(view -> {
            View focused = menu.findFocus();
            if (focused != null) focused.clearFocus();
            menu.setVisibility(View.INVISIBLE);
        });
        title.setOnClickListener(view -> confirmTitle(menu, settings));
        quickSave.setContentDescription("Quick Save");
        quickSave.setOnClickListener(view -> quickSave(quickSave, settings));
        quickLoad.setContentDescription("Quick Load");
        quickLoad.setOnClickListener(view -> new AlertDialog.Builder(context)
                .setTitle("Quick Load")
                .setMessage("Load slot 99? Unsaved progress will be lost.")
                .setNegativeButton("No", null)
                .setPositiveButton("Yes", (dialog, which) -> quickLoad(menu, settings))
                .show());
        View[] current = {null};
        reset.setOnClickListener(view -> {
            View page = current[0];
            AlertDialog confirmation = new AlertDialog.Builder(context).setTitle("Restore Defaults")
                    .setMessage("Restore the settings on this page?")
                    .setNegativeButton("No", null)
                    .setPositiveButton("Yes", (dialog, which) -> {
                        if (page == null) resetCheatSwitches(menu);
                        else resetPage(page);
                    }).show();
            confirmation.getButton(AlertDialog.BUTTON_POSITIVE).setAllCaps(false);
            confirmation.getButton(AlertDialog.BUTTON_NEGATIVE).setAllCaps(false);
        });
        proficiencyTab.setOnClickListener(view -> {
            menu.setBackground(menuBackground);
            current[0] = proficiency;
            reset.setEnabled(false);
            showPage(original, visibility, pages, 0);
            proficiency.refresh();
        });
        enemyTab.setOnClickListener(view -> {
            menu.setBackground(menuBackground);
            current[0] = enemy;
            reset.setEnabled(true);
            showPage(original, visibility, pages, 1);
            enemy.load();
        });
        speedTab.setOnClickListener(view -> {
            menu.setBackground(menuBackground);
            current[0] = speed;
            reset.setEnabled(true);
            showPage(original, visibility, pages, 2);
        });
        graphicsTab.setOnClickListener(view -> {
            menu.setBackgroundColor(Color.TRANSPARENT);
            current[0] = graphics;
            reset.setEnabled(true);
            showPage(original, visibility, pages, 3);
        });
        Runnable showCheats = () -> {
            menu.setBackground(menuBackground);
            current[0] = null;
            reset.setEnabled(true);
            showPage(original, visibility, pages, -1);
        };
        menuTab.setOnClickListener(view -> {
            showCheats.run();
            try {
                if (settings.isInBattle()) {
                    for (android.view.ViewParent parent = cheatControls.getParent();
                            parent instanceof View; parent = parent.getParent()) {
                        if (parent instanceof ScrollView) ((ScrollView) parent).scrollTo(0, 0);
                        if (parent == menu) break;
                    }
                }
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                android.util.Log.w("TLRSettings", "Could not check battle state", failure);
            }
        });
        Runnable prepareMenu = () -> {
            try {
                if (!settings.isInBattle() || current[0] != null) return;
                for (android.view.ViewParent parent = cheatControls.getParent();
                        parent instanceof View; parent = parent.getParent()) {
                    if (parent instanceof ScrollView) ((ScrollView) parent).scrollTo(0, 0);
                    if (parent == menu) break;
                }
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                android.util.Log.w("TLRSettings", "Could not select battle opening page", failure);
            }
        };
        menu.setTag(prepareMenu);
    }

    private static void confirmTitle(LinearLayout menu, OverlaySettings settings) {
        Context context = menu.getContext();
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Return to Title")
                .setMessage("End the current session? Unsaved progress will be lost.")
                .setNegativeButton("No", null)
                .setPositiveButton("Yes", (ignored, which) -> {
                    try {
                        requestTitleReset(settings);
                        menu.setVisibility(View.INVISIBLE);
                    } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                        new AlertDialog.Builder(context).setMessage("Could not request a return to title.")
                                .setPositiveButton("OK", null).show();
                    }
                }).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setAllCaps(false);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setAllCaps(false);
    }

    private static void requestTitleReset(OverlaySettings settings)
            throws IOException, ReflectiveOperationException {
        long address = 0x7DFF908L;
        settings.writeInt(address, settings.readInt(address) + 1);
    }

    private static void quickLoad(LinearLayout menu, OverlaySettings settings) {
        final long stateAddress = 0x88841ACL;
        final long acknowledgedAddress = 0x88841B0L;
        final long requestAddress = 0x8891CF4L;
        final int request;
        try {
            int state = settings.readInt(stateAddress);
            int previous = settings.readInt(requestAddress);
            if (state == 2 || state == 3 || previous != settings.readInt(acknowledgedAddress))
                throw new IOException("Quick Load is already pending.");
            if (settings.readInt(OverlaySettings.QUICK_SAVE_REQUEST)
                    != settings.readInt(OverlaySettings.QUICK_SAVE_ACK))
                throw new IOException("Wait for Quick Save to finish.");
            request = previous == Integer.MAX_VALUE ? 1 : previous + 1;
            settings.writeInt(requestAddress, request);
            menu.setVisibility(View.INVISIBLE);
        } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
            quickLoadMessage(menu, failure.getMessage());
            return;
        }
        Handler handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            final long deadline = android.os.SystemClock.uptimeMillis() + 30000;
            boolean checkedTitle;

            @Override public void run() {
                try {
                    boolean accepted = settings.readInt(acknowledgedAddress) == request;
                    int state = accepted ? settings.readInt(stateAddress) : 1;
                    if (!checkedTitle) {
                        checkedTitle = true;
                        if (state == 1) requestTitleReset(settings);
                    }
                    if (state == 4) return;
                    if (state == 5) {
                        quickLoadMessage(menu, "Could not load slot 99.");
                        return;
                    }
                    if (android.os.SystemClock.uptimeMillis() >= deadline) {
                        quickLoadMessage(menu, "Quick Load is still pending. Restart the game to retry.");
                        return;
                    }
                    handler.postDelayed(this, 150);
                } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                    quickLoadMessage(menu, failure.getMessage());
                }
            }
        }, 800);
    }

    private static void quickLoadMessage(View view, String message) {
        android.widget.Toast.makeText(view.getContext(),
                message == null ? "Quick Load failed." : message,
                android.widget.Toast.LENGTH_SHORT).show();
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

    private static void quickSave(Button button, OverlaySettings settings) {
        Handler handler = new Handler(Looper.getMainLooper());
        try {
            if (settings.isInBattle()) {
                quickSaveMessage(button, "Quick Save is unavailable in battle.");
                return;
            }
            button.setEnabled(false);
            handler.postDelayed(() -> {
                try {
                    int request = settings.requestQuickSave();
                    long deadline = android.os.SystemClock.uptimeMillis() + 12000;
                    handler.post(new Runnable() {
                        @Override public void run() {
                            try {
                                if (settings.readInt(OverlaySettings.QUICK_SAVE_ACK) == request) {
                                    int result = settings.readInt(OverlaySettings.QUICK_SAVE_RESULT);
                                    String message;
                                    switch (result) {
                                        case 1: message = "Quick Save complete."; break;
                                        case 3: message = "Quick Save blocked: field state."; break;
                                        case 4: message = "Quick Save blocked: save/load window."; break;
                                        case 5: message = "Quick Save blocked: menu state."; break;
                                        case 6: message = "Quick Save blocked: equipment window."; break;
                                        default: message = "Quick Save failed (result " + result + ").";
                                    }
                                    quickSaveMessage(button, message);
                                } else if (android.os.SystemClock.uptimeMillis() < deadline) {
                                    handler.postDelayed(this, 100);
                                } else {
                                    quickSaveMessage(button, "Quick Save result is still pending.");
                                }
                            } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                                quickSaveMessage(button, "Could not read the Quick Save result.");
                            }
                        }
                    });
                } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                    quickSaveMessage(button, failure.getMessage());
                }
            }, 100);
        } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
            quickSaveMessage(button, failure.getMessage());
        }
    }

    private static void quickSaveMessage(Button button, String message) {
        button.setEnabled(true);
        android.widget.Toast.makeText(button.getContext(), message == null ? "Quick Save failed." : message,
                android.widget.Toast.LENGTH_SHORT).show();
    }

    private static void resetCheatSwitches(View view) {
        if (view instanceof Spinner && REQUEST_MODE_CONTROL.equals(view.getTag())) {
            ((Spinner) view).setSelection(Setting.EQUIPMENT_REQUEST_MODE.defaultValue);
        } else if (view instanceof Switch) {
            Switch toggle = (Switch) view;
            if (toggle.isShown() && toggle.isChecked()) toggle.performClick();
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) resetCheatSwitches(group.getChildAt(i));
        }
    }

    private static LinearLayout insertCheatControls(LinearLayout menu, OverlaySettings settings, ClassLoader loader) {
        Context context = menu.getContext();
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.rgb(28, 33, 43));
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
                    list.setBackgroundColor(Color.rgb(28, 33, 43));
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
        new TeleportControls(panel, menu, settings, 0);
        new TeleportControls(panel, menu, settings, 1);
        addSavedToggle(panel, settings, GameToggles.CRAFTING, "Craft Without Materials", status);
        addSavedToggle(panel, settings, GameToggles.ITEM_ARTS, "Keep Item Art Components", status);
        addSavedToggle(panel, settings, GameToggles.PARTY_XP, "Growth XP ×500", status);
        Switch autoTraining = addSavedToggle(panel, settings, GameToggles.AUTO_TRAINING, "Auto Training (Test)", status);
        Runnable updateScreen = () -> {
            Context owner = context;
            while (owner instanceof android.content.ContextWrapper && !(owner instanceof android.app.Activity)) {
                Context next = ((android.content.ContextWrapper) owner).getBaseContext();
                if (next == owner) break;
                owner = next;
            }
            if (owner instanceof android.app.Activity) {
                ((android.app.Activity) owner).getWindow().getDecorView().setKeepScreenOn(autoTraining.isChecked());
            } else {
                status.setText("Keep Screen On is unavailable.");
                status.setVisibility(View.VISIBLE);
            }
        };
        autoTraining.setOnCheckedChangeListener((button, checked) -> updateScreen.run());
        updateScreen.run();
        panel.addOnAttachStateChangeListener(new AutoTraining(settings, loader));
        addPartyPresets(panel, settings, loader);
        addEquipmentRequestMode(panel, settings, status);
        panel.addView(status);
        new InventoryControls(panel, menu, settings, loader);
        return panel;
    }

    private static void addEquipmentRequestMode(LinearLayout panel, OverlaySettings settings, TextView status) {
        Context context = panel.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 48));
        TextView title = label(context, "Equipment Requests", 15);
        title.setTextColor(ACCENT_TEXT);
        title.setTypeface(null, Typeface.BOLD);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Spinner modes = new Spinner(context, Spinner.MODE_DROPDOWN);
        modes.setTag(REQUEST_MODE_CONTROL);
        modes.setAdapter(InventoryControls.options(context, java.util.Arrays.asList("Normal", "Off", "All")));
        row.addView(modes, new LinearLayout.LayoutParams(dp(context, 145), dp(context, 42)));
        panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
        Setting setting = Setting.EQUIPMENT_REQUEST_MODE;
        try {
            settings.restoreGraphics(setting);
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
            android.util.Log.w("TLRSettings", "Could not restore equipment request setting", failure);
        }
        modes.setSelection(settings.current(setting));
        modes.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == settings.current(setting)) return;
                try {
                    settings.apply(setting, position);
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    modes.setSelection(settings.current(setting));
                    partyMessage(status, "Could not change Equipment Requests.");
                    android.util.Log.w("TLRSettings", "Could not change equipment request setting", failure);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private static void addPartyPresets(LinearLayout panel, OverlaySettings settings, ClassLoader loader) {
        Context context = panel.getContext();
        TextView status = help(context, "");
        status.setVisibility(View.GONE);
        LinearLayout presetsRow = new LinearLayout(context);
        presetsRow.setGravity(Gravity.CENTER_VERTICAL);
        presetsRow.setMinimumHeight(dp(context, 48));
        TextView presetTitle = label(context, "Party Presets", 15);
        presetTitle.setTextColor(ACCENT_TEXT);
        presetTitle.setTypeface(null, Typeface.BOLD);
        presetTitle.setPadding(0, 0, dp(context, 6), 0);
        presetsRow.addView(presetTitle, new LinearLayout.LayoutParams(-2, -2));
        panel.addView(presetsRow, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < 3; i++) {
            final int slot = i;
            LinearLayout group = new LinearLayout(context);
            group.setGravity(Gravity.CENTER_VERTICAL);
            group.setPadding(dp(context, 3), 0, dp(context, 3), 0);
            TextView title = label(context, String.valueOf(i + 1), 11);
            title.setTextColor(ACCENT_TEXT);
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, 0, dp(context, 3), 0);
            group.addView(title, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout row = new LinearLayout(context);
            group.addView(row, new LinearLayout.LayoutParams(0, -2, 1));
            Button save = footerButton(context, "Save", Color.WHITE, Color.rgb(84, 91, 101));
            save.setMinWidth(0);
            save.setMinimumWidth(0);
            save.setPadding(0, 0, 0, 0);
            save.setTextSize(12);
            save.setSingleLine(true);
            android.graphics.drawable.Drawable saveBackground = save.getBackground();
            android.content.res.ColorStateList saveTextColors = save.getTextColors();
            android.graphics.drawable.GradientDrawable savedBackground = new android.graphics.drawable.GradientDrawable();
            savedBackground.setColor(Color.rgb(64, 144, 97));
            savedBackground.setCornerRadius(dp(context, 4));
            Button load = footerButton(context, "Load", Color.WHITE, Color.rgb(56, 140, 195));
            load.setMinWidth(0);
            load.setMinimumWidth(0);
            load.setPadding(0, 0, 0, 0);
            load.setTextSize(12);
            load.setSingleLine(true);
            LinearLayout.LayoutParams loadSize = new LinearLayout.LayoutParams(0, dp(context, 30), 1);
            loadSize.leftMargin = dp(context, 4);
            row.addView(save, new LinearLayout.LayoutParams(0, dp(context, 30), 1));
            row.addView(load, loadSize);
            presetsRow.addView(group, new LinearLayout.LayoutParams(0, -2, 1));
            Runnable updateButtons = () -> {
                boolean occupied = !settings.savedParty(slot).isEmpty();
                load.setEnabled(occupied);
                save.setText(occupied ? "Saved" : "Save");
                if (occupied) {
                    save.setBackground(savedBackground);
                    save.setTextColor(Color.WHITE);
                } else {
                    save.setBackground(saveBackground);
                    save.setTextColor(saveTextColors);
                }
            };
            updateButtons.run();
            Runnable performSave = () -> {
                try {
                    List<GameProficiency.PartyUnion> party = GameProficiency.readParty(loader);
                    String encoded = encodeParty(party);
                    decodeParty(encoded);
                    settings.saveParty(slot, encoded);
                    updateButtons.run();
                    partyMessage(status, "Party Preset " + (slot + 1) + " saved.");
                } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                    partyMessage(status, failure.getMessage());
                }
            };
            save.setOnClickListener(view -> {
                if (settings.savedParty(slot).isEmpty()) {
                    performSave.run();
                } else {
                    new AlertDialog.Builder(context).setTitle("Overwrite Party Preset " + (slot + 1) + "?")
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Overwrite", (dialog, which) -> performSave.run()).show();
                }
            });
            save.setOnLongClickListener(view -> {
                if (settings.savedParty(slot).isEmpty()) return true;
                new AlertDialog.Builder(context).setTitle("Delete Party Preset " + (slot + 1) + "?")
                        .setMessage("Delete this saved party configuration?")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (dialog, which) -> {
                            try {
                                settings.saveParty(slot, "");
                                updateButtons.run();
                                partyMessage(status, "Party Preset " + (slot + 1) + " deleted.");
                            } catch (IOException failure) {
                                partyMessage(status, failure.getMessage());
                            }
                        }).show();
                return true;
            });
            load.setOnLongClickListener(view -> {
                String saved = settings.savedParty(slot);
                StringBuilder report = new StringBuilder("Preset ").append(slot + 1);
                String[] rows = saved.split("\n", -1);
                for (int rowIndex = 0; rowIndex < rows.length; rowIndex++) {
                    String savedRow = rows[rowIndex];
                    int fields = savedRow.isEmpty() ? 0 : savedRow.split("\\|", -1).length;
                    report.append("\nSaved row ").append(rowIndex + 1).append(" (").append(fields)
                            .append(" fields): ").append(savedRow.replace("\r", "\\r"));
                }
                List<GameProficiency.PartyUnion> decoded = null;
                try {
                    decoded = decodeParty(saved);
                    report.append("\nDecode: OK (").append(decoded.size()).append(" unions)");
                } catch (IOException failure) {
                    report.append("\nDecode: ").append(failure.getMessage());
                }
                try {
                    report.append("\n").append(GameProficiency.describeLivePartySlots(loader));
                    if (decoded != null) {
                        GameProficiency.checkPartyPreset(loader, decoded);
                        report.append("\nChecks before load: OK");
                    }
                } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                    report.append("\nCurrent party check: ").append(failure.getMessage());
                }
                for (String line : report.toString().split("\n"))
                    android.util.Log.i("TLRPartyPreset", line);
                new AlertDialog.Builder(context).setTitle("Party Preset Diagnostics")
                        .setMessage(report.toString()).setPositiveButton("OK", null).show();
                return true;
            });
            load.setOnClickListener(view -> {
                try {
                    List<GameProficiency.PartyUnion> party = decodeParty(settings.savedParty(slot));
                    GameProficiency.checkPartyPreset(loader, party);
                    new AlertDialog.Builder(context).setTitle("Load Party Preset " + (slot + 1) + "?")
                            .setMessage(describeParty(party)).setNegativeButton("Cancel", null)
                            .setPositiveButton("Load", (dialog, which) -> {
                                try {
                                    GameProficiency.checkPartyPreset(loader, party);
                                    ByteBuffer payload = ByteBuffer.allocate(96).order(ByteOrder.LITTLE_ENDIAN);
                                    java.util.Arrays.fill(payload.array(), (byte) 0xff);
                                    int sortOrder = 0;
                                    for (GameProficiency.PartyUnion union : party) {
                                        payload.position(union.index * 12);
                                        payload.putShort((short) (union.formation | (sortOrder++ << 9)));
                                        for (int member : union.members) payload.putShort((short) member);
                                    }
                                    int request = settings.requestParty(payload.array());
                                    partyMessage(status, "Loading party preset…");
                                    pollPartyLoad(status, settings, request, 0);
                                } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                                    partyMessage(status, failure.getMessage());
                                }
                            }).show();
                } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                    partyMessage(status, failure.getMessage());
                }
            });
        }
        panel.addView(status);
    }

    private static String encodeParty(List<GameProficiency.PartyUnion> party) {
        StringBuilder data = new StringBuilder();
        for (GameProficiency.PartyUnion union : party) {
            data.append(union.index).append('|').append(union.formation).append('|')
                    .append(cleanPartyName(union.formationName));
            for (int position = 0; position < 5; position++) {
                data.append('|').append(union.members[position]).append('|')
                        .append(cleanPartyName(union.names[position]));
            }
            data.append('\n');
        }
        return data.toString();
    }

    private static String cleanPartyName(String value) {
        return value == null ? "" : value.replace('|', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    private static List<GameProficiency.PartyUnion> decodeParty(String saved) throws IOException {
        List<GameProficiency.PartyUnion> party = new ArrayList<>();
        String[] rows = saved.split("\r?\n", -1);
        for (int i = 0; i < rows.length; i++) {
            if (rows[i].trim().isEmpty()) continue;
            String[] fields = rows[i].split("\\|", -1);
            // Older snapshots may omit empty names in the final position.
            if (fields.length == 12 && "-1".equals(fields[11]))
                fields = java.util.Arrays.copyOf(fields, 13);
            if (fields.length != 13 || party.size() >= 8)
                throw new IOException("Invalid saved party format in row " + (i + 1)
                        + " (" + fields.length + " fields).");
            int[] members = new int[5];
            String[] names = new String[5];
            try {
                for (int position = 0; position < 5; position++) {
                    members[position] = Integer.parseInt(fields[3 + 2 * position].trim());
                    names[position] = fields[4 + 2 * position] == null ? "" : fields[4 + 2 * position];
                }
                party.add(new GameProficiency.PartyUnion(Integer.parseInt(fields[0].trim()),
                        Integer.parseInt(fields[1].trim()), fields[2], members, names));
            } catch (NumberFormatException failure) {
                throw new IOException("Invalid saved party numbers in row " + (i + 1) + ".", failure);
            }
        }
        if (party.isEmpty()) throw new IOException("The saved party is empty.");
        return party;
    }

    private static String describeParty(List<GameProficiency.PartyUnion> party) {
        StringBuilder text = new StringBuilder();
        int displayOrder = 1;
        for (GameProficiency.PartyUnion union : party) {
            if (text.length() != 0) text.append("\n\n");
            text.append("Union ").append(displayOrder++).append(" · ").append(union.formationName);
            for (int position = 0; position < 5; position++) {
                text.append("\n").append(position == 0 ? "Leader" : "Slot " + (position + 1))
                        .append(" · ").append(union.members[position] == -1 ? "Empty" : union.names[position]);
            }
        }
        return text.toString();
    }

    private static void partyMessage(TextView status, String message) {
        status.setText(message == null ? "Party preset operation failed." : message);
        status.setVisibility(View.VISIBLE);
    }

    private static void pollPartyLoad(TextView status, OverlaySettings settings, int request, int attempt) {
        status.postDelayed(() -> {
            try {
                if (settings.readInt(0x8884188L) == request) {
                    partyMessage(status, settings.readInt(0x888418CL) == 1 ? "Party preset loaded."
                            : "Load rejected. The current party was not changed.");
                } else if (attempt < 80) {
                    pollPartyLoad(status, settings, request, attempt + 1);
                } else {
                    partyMessage(status, "Waiting for the game to resume.");
                }
            } catch (IOException | ReflectiveOperationException | RuntimeException failure) {
                partyMessage(status, failure.getMessage());
            }
        }, 75);
    }

    private static final class InventoryControls {
        private static final long PAYLOAD = 0x7DFF90CL;
        private static final long REQUEST = 0x7DFF910L;
        private static final long REQUEST_FRAME = 0x7DFF914L;
        private static final long FREE_MOVEMENT = 0x8884104L;
        private static final long FIELD_FRAME = 0x8884108L;
        private static final long ACKNOWLEDGEMENT = 0x8884130L;
        private static final long RESULT = ACKNOWLEDGEMENT + 4;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final EnumMap<GameProficiency.InventoryCategory, List<GameProficiency.InventoryItem>> catalog =
                new EnumMap<>(GameProficiency.InventoryCategory.class);
        private final OverlaySettings settings;
        private final ClassLoader loader;
        private final Spinner items;
        private final EditText quantity;
        private final Button add;
        private final TextView message;
        private GameProficiency.InventoryCategory category;
        private boolean pending;
        private boolean catalogLoading;
        private boolean catalogRetry;
        private final Runnable retryCatalog = new Runnable() {
            @Override public void run() {
                if (catalogRetry && !catalogLoading && category != null && items.isShown()) {
                    select(category);
                }
                handler.postDelayed(this, 2000);
            }
        };

        InventoryControls(LinearLayout panel, View menu, OverlaySettings settings, ClassLoader loader) {
            this.settings = settings;
            this.loader = loader;
            Context context = panel.getContext();
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(context, 48));
            TextView title = label(context, "Add Item", 15);
            title.setTextColor(ACCENT_TEXT);
            title.setTypeface(null, Typeface.BOLD);
            title.setPadding(0, 0, dp(context, 8), 0);
            row.addView(title);
            Button categories = button(context, "Category ▾");
            categories.setTextColor(Color.WHITE);
            categories.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            categories.setSingleLine(true);
            categories.setEllipsize(TextUtils.TruncateAt.END);
            GameProficiency.InventoryCategory[] choices = GameProficiency.InventoryCategory.values();
            ListPopupWindow categoryMenu = new ListPopupWindow(context);
            categoryMenu.setAnchorView(categories);
            categoryMenu.setModal(true);
            categoryMenu.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, choices));
            categories.setOnClickListener(view -> {
                categoryMenu.setWidth(Math.max(categories.getWidth(), dp(context, 220)));
                categoryMenu.show();
            });
            TextView categoryMeasure = label(context, "", 12);
            float categoryTextWidth = 0;
            for (GameProficiency.InventoryCategory option : choices) {
                categoryTextWidth = Math.max(categoryTextWidth, categoryMeasure.getPaint().measureText(option.toString()));
            }
            int categoryWidth = (int) Math.ceil(categoryTextWidth) + dp(context, 68);
            categoryWidth = Math.min(categoryWidth, context.getResources().getDisplayMetrics().widthPixels * 43 / 100);
            row.addView(categories, new LinearLayout.LayoutParams(categoryWidth, dp(context, 42)));
            items = new Spinner(context, Spinner.MODE_DROPDOWN);
            showItemHint("Item");
            row.addView(items, new LinearLayout.LayoutParams(0, dp(context, 42), 1));
            quantity = new EditText(context);
            quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            quantity.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
            quantity.setGravity(Gravity.CENTER);
            quantity.setSingleLine();
            quantity.setTextColor(Color.WHITE);
            quantity.setTextSize(12);
            quantity.setText("1");
            quantity.setEnabled(false);
            row.addView(quantity, new LinearLayout.LayoutParams(dp(context, 55), dp(context, 42)));
            quantity.setOnClickListener(view -> {
                ViewGroup.LayoutParams raw = menu.getLayoutParams();
                if (!(raw instanceof android.view.WindowManager.LayoutParams)) return;
                android.view.WindowManager.LayoutParams layout = (android.view.WindowManager.LayoutParams) raw;
                layout.flags &= ~android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
                android.view.WindowManager windows = (android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
                windows.updateViewLayout(menu, layout);
                quantity.requestFocus();
                quantity.post(() -> ((android.view.inputmethod.InputMethodManager)
                        context.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(
                                quantity, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));
            });
            quantity.setOnFocusChangeListener((view, focused) -> {
                if (focused) return;
                ViewGroup.LayoutParams raw = menu.getLayoutParams();
                if (!(raw instanceof android.view.WindowManager.LayoutParams) || menu.getParent() == null) return;
                android.view.WindowManager.LayoutParams layout = (android.view.WindowManager.LayoutParams) raw;
                layout.flags |= android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
                ((android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).updateViewLayout(menu, layout);
            });
            add = button(context, "Add");
            add.setEnabled(false);
            row.addView(add, new LinearLayout.LayoutParams(-2, dp(context, 42)));
            panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
            message = help(context, "Add items while freely exploring.");
            panel.addView(message);
            categoryMenu.setOnItemClickListener((parent, view, position, id) -> {
                categoryMenu.dismiss();
                GameProficiency.InventoryCategory choice = choices[position];
                categories.setText(choice + " ▾");
                if (choice != category) select(choice);
            });
            row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {
                    handler.removeCallbacks(retryCatalog);
                    handler.post(retryCatalog);
                }
                @Override public void onViewDetachedFromWindow(View view) {
                    handler.removeCallbacks(retryCatalog);
                }
            });
            add.setOnClickListener(view -> submit());
        }

        private static <T> ArrayAdapter<T> options(Context context, List<T> values) {
            ArrayAdapter<T> adapter = new ArrayAdapter<T>(context, android.R.layout.simple_spinner_item, values) {
                @Override public View getView(int position, View convertView, ViewGroup parent) {
                    TextView view = (TextView) super.getView(position, convertView, parent);
                    view.setSingleLine(true);
                    view.setEllipsize(TextUtils.TruncateAt.END);
                    view.setTextColor(Color.WHITE);
                    view.setTextSize(12);
                    return view;
                }
            };
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            return adapter;
        }

        private void select(GameProficiency.InventoryCategory choice) {
            category = choice;
            catalogRetry = false;
            quantity.setText(choice.singleItem() ? "1" : "99");
            quantity.setEnabled(!choice.singleItem());
            add.setEnabled(false);
            List<GameProficiency.InventoryItem> cached = catalog.get(choice);
            if (cached != null) {
                showItems(cached);
                return;
            }
            showItemHint("Loading…");
            if (catalogLoading) {
                catalogRetry = true;
                return;
            }
            catalogLoading = true;
            new Thread(() -> {
                try {
                    List<GameProficiency.InventoryItem> result = GameProficiency.inventoryItems(loader, choice);
                    handler.post(() -> {
                        catalogLoading = false;
                        catalog.put(choice, result);
                        if (category == choice) showItems(result);
                        else if (category != null && !catalog.containsKey(category)) select(category);
                    });
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    handler.post(() -> {
                        catalogLoading = false;
                        if (category != choice) {
                            if (category != null && !catalog.containsKey(category)) select(category);
                            return;
                        }
                        catalogRetry = true;
                        showItemHint("Unavailable");
                        if (!pending) message.setText("Enter a map to load items.");
                    });
                }
            }, "tlr-inventory-catalog").start();
        }

        private void showItems(List<GameProficiency.InventoryItem> values) {
            if (values.isEmpty()) {
                showItemHint("No items");
            } else {
                items.setAdapter(options(items.getContext(), values));
                items.setEnabled(true);
            }
            if (!pending) message.setText(values.isEmpty() ? "No items found." : "Add items while freely exploring.");
            updateButton();
        }

        private void showItemHint(String text) {
            items.setEnabled(false);
            items.setAdapter(options(items.getContext(), java.util.Collections.singletonList(text)));
        }

        private void updateButton() {
            add.setEnabled(!pending && items.getSelectedItem() instanceof GameProficiency.InventoryItem);
        }

        private int read(long address) throws IOException, ReflectiveOperationException {
            return ByteBuffer.wrap(settings.readBytes(address)).order(ByteOrder.LITTLE_ENDIAN).getInt();
        }

        private void write(long address, int value) throws IOException, ReflectiveOperationException {
            settings.writeBytes(address, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array());
        }

        private void submit() {
            quantity.clearFocus();
            Object selected = items.getSelectedItem();
            if (pending || category == null || !(selected instanceof GameProficiency.InventoryItem)) return;
            int amount;
            try {
                amount = category.singleItem() ? 1 : Integer.parseInt(quantity.getText().toString());
            } catch (NumberFormatException ignored) {
                amount = 0;
            }
            if (amount < 1 || amount > 99) {
                message.setText("Enter a quantity from 1 to 99.");
                return;
            }
            GameProficiency.InventoryItem item = (GameProficiency.InventoryItem) selected;
            final int requestedAmount = amount;
            try {
                int frame = read(FIELD_FRAME);
                pending = true;
                updateButton();
                handler.postDelayed(() -> send(item, requestedAmount, frame), 120);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                message.setText("Could not read the current field state.");
            }
        }

        private void send(GameProficiency.InventoryItem item, int amount, int oldFrame) {
            try {
                int frame = read(FIELD_FRAME);
                int previous = read(REQUEST);
                if (frame != oldFrame && read(FREE_MOVEMENT) != 0
                        && previous == read(ACKNOWLEDGEMENT) && !settings.isInBattle()) {
                    write(PAYLOAD, item.key << 8 | amount);
                    write(REQUEST_FRAME, frame);
                    write(REQUEST, previous + 1);
                    message.setText("Adding " + item.name + "…");
                    poll(previous + 1, item.name, 20);
                    return;
                }
                message.setText("Add items while freely exploring.");
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                message.setText("Could not send the item request. Check inventory before retrying.");
            }
            pending = false;
            updateButton();
        }

        private void poll(int request, String item, int remaining) {
            handler.postDelayed(() -> {
                try {
                    if (read(ACKNOWLEDGEMENT) == request) {
                        int count = read(RESULT);
                        if (count > 0) message.setText("Added " + count + " × " + item + ".");
                        else if (count >= -1) message.setText("Inventory limit reached.");
                        else if (count == -3) message.setText("Add items while freely exploring.");
                        else message.setText("The game rejected this item.");
                    } else if (remaining > 0) {
                        poll(request, item, remaining - 1);
                        return;
                    } else {
                        message.setText("Request pending. Check inventory after resuming exploration.");
                    }
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    message.setText("Could not confirm the item request. Check inventory.");
                }
                pending = false;
                updateButton();
            }, 100);
        }
    }

    private static final class TeleportControls {
        private static final long MAILBOX = 0x8884000L;
        private static final long COMMAND = 0x7DFF900L;
        private static final int ACKNOWLEDGED = 56;
        private static final int CAPTURE = 1;
        private static final int RETURN = 2;
        private static final int CLEAR = 3;
        private final OverlaySettings settings;
        private final View menu;
        private final android.content.SharedPreferences positionPreferences;
        private final String positionKey;
        private final long slot;
        private final long commandAddress;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Switch capture;
        private final Button restore;
        private final TextView status;
        private final TextView coordinates;
        private final Runnable check = this::check;
        private final Runnable availability = this::refreshAvailability;
        private boolean pending;
        private int lastFrame;
        private String saved;
        private int request;
        private int command;
        private int checksRemaining;
        private boolean hideOnLaunch;

        TeleportControls(LinearLayout panel, View menu, OverlaySettings settings, int index) {
            this.settings = settings;
            this.menu = menu;
            positionPreferences = panel.getContext().getSharedPreferences("tlr_saved_positions", Context.MODE_PRIVATE);
            positionKey = "position_" + index;
            slot = MAILBOX + index * 0x80L;
            commandAddress = COMMAND + index * 4L;
            Context context = panel.getContext();
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = label(context, "Save Position " + (index + 1), 15);
            name.setTextColor(ACCENT_TEXT);
            name.setTypeface(null, Typeface.BOLD);
            row.addView(name);
            coordinates = label(context, "", 11);
            coordinates.setTextColor(HELP_TEXT);
            coordinates.setSingleLine(true);
            coordinates.setEllipsize(TextUtils.TruncateAt.END);
            coordinates.setPadding(dp(context, 14), 0, dp(context, 8), 0);
            row.addView(coordinates, new LinearLayout.LayoutParams(0, -2, 1));
            restore = button(context, "Teleport");
            restore.setPadding(0, 0, 0, 0);
            restore.setEnabled(false);
            row.addView(restore, new LinearLayout.LayoutParams(dp(context, 74), dp(context, 40)));
            capture = new Switch(context);
            capture.setContentDescription("Save Position " + (index + 1));
            LinearLayout.LayoutParams captureLayout = new LinearLayout.LayoutParams(-2, -2);
            captureLayout.leftMargin = dp(context, 6);
            row.addView(capture, captureLayout);
            row.setMinimumHeight(dp(context, 48));
            panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
            status = help(context, "");
            status.setVisibility(View.GONE);
            panel.addView(status);
            capture.setOnClickListener(view -> start(capture.isChecked() ? CAPTURE : CLEAR));
            restore.setOnClickListener(view -> {
                if (restore.isEnabled()) start(RETURN);
                else restore.setEnabled(false);
            });
            row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) { handler.post(availability); }
                @Override public void onViewDetachedFromWindow(View view) {
                    handler.removeCallbacks(availability);
                    handler.removeCallbacks(check);
                }
            });
        }

        private boolean canReturn() {
            if (pending || saved == null || !capture.isChecked()) return false;
            try {
                int frame = readWord(MAILBOX + 0x108);
                boolean recent = frame != lastFrame;
                lastFrame = frame;
                int other = readWord((slot == MAILBOX ? MAILBOX + 0x80 : MAILBOX) + 52);
                return recent && !settings.isInBattle()
                        && (readWord(MAILBOX + 0x104) != 0 || readWord(MAILBOX + 0x118) != 0)
                        && other != 1 && other != 2;
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                return false;
            }
        }

        private void refreshAvailability() {
            boolean visible = capture.isShown();
            if (saved == null && !pending && positionPreferences.contains(positionKey)) restoreSavedPosition();
            restore.setEnabled(visible && canReturn());
            handler.postDelayed(availability, visible ? 300 : 900);
        }

        private void restoreSavedPosition() {
            try {
                byte[] bytes = android.util.Base64.decode(positionPreferences.getString(positionKey, ""), android.util.Base64.NO_WRAP);
                if (bytes.length != 48) throw new IllegalArgumentException("Invalid saved position");
                ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                String name = new String(bytes, 0, 16, StandardCharsets.UTF_16LE);
                if (!name.matches("[A-Z0-9]{3}_[A-Z0-9]{4}")) throw new IllegalArgumentException("Invalid map");
                for (int offset = 24; offset < 48; offset += 4)
                    if (!Float.isFinite(data.getFloat(offset))) throw new IllegalArgumentException("Invalid coordinates");
                if (read(52) == 1 || read(52) == 2) return;
                if (!settings.restorePosition(slot == MAILBOX ? 0 : 1, bytes)) return;
                saved = String.format(Locale.US, "%s (%.0f, %.0f, %.0f)", name,
                        data.getFloat(24), data.getFloat(28), data.getFloat(32));
                coordinates.setText(saved);
                capture.setChecked(true);
            } catch (IllegalArgumentException failure) {
                positionPreferences.edit().remove(positionKey).apply();
                showError("Saved position data is invalid.");
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                android.util.Log.w("TLRSettings", "Waiting to restore saved position", failure);
            }
        }

        private void showError(String message) {
            status.setText(message);
            status.setVisibility(View.VISIBLE);
        }

        private int readWord(long address) throws IOException, ReflectiveOperationException {
            return ByteBuffer.wrap(settings.readBytes(address)).order(ByteOrder.LITTLE_ENDIAN).getInt();
        }

        private int read(int offset) throws IOException, ReflectiveOperationException {
            return readWord(slot + offset);
        }

        private void writeCommand(int value) throws IOException, ReflectiveOperationException {
            int previous = readWord(commandAddress);
            command = ((previous & ~3) + 4) | value;
            settings.writeBytes(commandAddress, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(command).array());
        }

        private void start(int action) {
            handler.removeCallbacks(check);
            restore.setEnabled(false);
            try {
                writeCommand(action);
                request = action;
                pending = action != CLEAR;
                hideOnLaunch = action == RETURN;
                status.setVisibility(View.GONE);
                if (action == CLEAR) {
                    positionPreferences.edit().remove(positionKey).apply();
                    saved = null;
                    coordinates.setText("");
                    return;
                }
                checksRemaining = action == CAPTURE ? 20 : 900;
                if (action == CAPTURE) coordinates.setText("…");
                handler.postDelayed(check, action == RETURN ? 100 : 500);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                fail("Could not contact the game to change the saved position.");
            }
        }

        private void check() {
            try {
                if (read(ACKNOWLEDGED) == command) {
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
                        ByteBuffer position = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN);
                        for (int offset = 0; offset < 48; offset += 4) position.putInt(read(offset));
                        if (!positionPreferences.edit().putString(positionKey,
                                android.util.Base64.encodeToString(position.array(), android.util.Base64.NO_WRAP)).commit()) {
                            showError("Could not save this position for the next launch.");
                        }
                        coordinates.setText(saved);
                        pending = false;
                        return;
                    }
                    int phase = read(52);
                    if (hideOnLaunch && (phase == 2 || phase == 3)) {
                        hideOnLaunch = false;
                        menu.setVisibility(View.INVISIBLE);
                    }
                    if (phase == 3 || phase == 4) {
                        pending = false;
                        if (phase == 4) showError("Teleport is unavailable here.");
                        return;
                    }
                }
                if (--checksRemaining > 0) {
                    handler.postDelayed(check, request == RETURN ? 100 : 500);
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
            pending = false;
            coordinates.setText("");
            showError(message);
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
        toggle.setTextColor(ACCENT_TEXT);
        toggle.setTextSize(15);
        toggle.setTypeface(null, Typeface.BOLD);
        toggle.setMinimumHeight(dp(panel.getContext(), 48));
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
        panel.setBackgroundColor(Color.argb(100, 28, 33, 43));
        int padding = dp(context, 8);
        panel.setPadding(padding, padding, padding, padding);
        addGraphicsChoice(panel, settings, Setting.FPS_LIMIT, "Frame Rate Limit", " FPS", 120);
        addGraphicsChoice(panel, settings, Setting.RENDER_SCALE, "3D Render Scale", "%", 100);
        panel.addView(help(context, "Game Default uses the original settings. FPS is a cap. Both settings are saved."));
        return pageScroll(panel);
    }

    private static void addGraphicsChoice(LinearLayout panel, OverlaySettings settings, Setting setting,
            String title, String suffix, int maximum) {
        Context context = panel.getContext();
        TextView value = heading(context, "");
        panel.addView(value);
        SeekBar slider = new SeekBar(context);
        slider.setMax(1 + (maximum - 30) / 5);
        slider.setContentDescription(title);
        panel.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        TextView status = help(context, "");
        status.setVisibility(View.GONE);
        panel.addView(status);
        Runnable refresh = () -> {
            int current = settings.current(setting);
            slider.setProgress(current == 0 ? 0 : 1 + (current - 30) / 5);
            value.setText(title + "   " + (current == 0 ? "Game Default" : current + suffix));
        };
        try {
            settings.restoreGraphics(setting);
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
            status.setText("Could not restore " + title + ".");
            status.setVisibility(View.VISIBLE);
        }
        refresh.run();
        IntConsumer apply = next -> {
            try {
                settings.apply(setting, next);
                status.setVisibility(View.GONE);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                status.setText("Could not change " + title + ".");
                status.setVisibility(View.VISIBLE);
            }
            refresh.run();
        };
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) apply.accept(progress == 0 ? 0 : 30 + (progress - 1) * 5);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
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
        private final Button categoryPicker;
        private final Button encounterPicker;
        private final ListPopupWindow suggestions;
        private final TextView status;
        private final LinearLayout multipliers;
        private List<EncounterCatalog.Option> catalog;
        private boolean selectionLoaded;
        private EncounterCatalog.Option applied = EncounterCatalog.NONE;
        private int category = EncounterCatalog.REGULAR;

        EnemyPage(Context context, OverlaySettings settings, ClassLoader loader) {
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
            ScrollView health = enemyHealthView(context, settings, loader);
            addEnemySlider(multipliers, settings, Setting.ENEMY_HP, "Enemy HP", 100, health);
            addEnemySlider(multipliers, settings, Setting.ENEMY_ATTACK, "Enemy Attack Damage", 50, null);
            multipliers.addView(help(context, "HP applies next battle. Attack damage applies to subsequent hits. Both reset on restart."));
            header.addView(multipliers);
            header.addView(heading(context, "Encounter Replacement"));
            LinearLayout selectors = new LinearLayout(context);
            selectors.setGravity(Gravity.CENTER_VERTICAL);
            String[] labels = {"Regular", "Rare", "Boss"};
            categoryPicker = button(context, "Regular ▾");
            selectors.addView(categoryPicker, new LinearLayout.LayoutParams(0, -2, 1));
            ListPopupWindow categoryMenu = new ListPopupWindow(context);
            categoryMenu.setAnchorView(categoryPicker);
            categoryMenu.setModal(true);
            categoryMenu.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_list_item_1, labels));
            categoryPicker.setOnClickListener(view -> {
                categoryMenu.setWidth(categoryPicker.getWidth());
                categoryMenu.show();
            });
            categoryMenu.setOnItemClickListener((parent, view, position, id) -> {
                categoryMenu.dismiss();
                category = position;
                showCategory();
            });
            encounterPicker = button(context, "Select Monster ▾");
            encounterPicker.setTextColor(Color.WHITE);
            encounterPicker.setEnabled(false);
            selectors.addView(encounterPicker, new LinearLayout.LayoutParams(0, -2, 2));
            header.addView(selectors);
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
            categoryPicker.setText(new String[]{"Regular ▾", "Rare ▾", "Boss ▾"}[category]);
            if (applied.formation >= 0 && applied.category == category) {
                encounterPicker.setText(applied.name + " ▾");
                encounterPicker.setTextColor(color(applied));
                return;
            }
            encounterPicker.setText("Select Monster ▾");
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
        private final ScrollView classScroll;
        private final LinearLayout classDetails;
        private final TextView battleEffects;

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
            selector.setDropDownWidth(Math.min(dp(context, 440),
                    context.getResources().getDisplayMetrics().widthPixels * 9 / 10));
            selector.setPadding(dp(context, 4), 0, dp(context, 18), 0);
            selector.setEnabled(false);
            refresh = button(context, "Refresh");
            controls.addView(selector, new LinearLayout.LayoutParams(dp(context, 144), -2));
            classScroll = new ScrollView(context);
            classScroll.setContentDescription("Class and class bonuses");
            classScroll.setScrollbarFadingEnabled(false);
            classDetails = new LinearLayout(context);
            classDetails.setOrientation(VERTICAL);
            classDetails.setPadding(0, 0, dp(context, 8), 0);
            classScroll.addView(classDetails, new ScrollView.LayoutParams(-1, -2));
            int columnHeight = dp(context, 56);
            LinearLayout.LayoutParams classColumn = new LinearLayout.LayoutParams(0, columnHeight, 1);
            classColumn.leftMargin = dp(context, 16);
            controls.addView(classScroll, classColumn);
            ScrollView battleScroll = new ScrollView(context);
            battleScroll.setContentDescription("Battle effects");
            battleEffects = label(context, "", 12);
            battleEffects.setPadding(0, 0, dp(context, 8), 0);
            battleScroll.addView(battleEffects, new ScrollView.LayoutParams(-1, -2));
            LinearLayout.LayoutParams battleColumn = new LinearLayout.LayoutParams(0, columnHeight, 1);
            battleColumn.leftMargin = dp(context, 12);
            controls.addView(battleScroll, battleColumn);
            refresh.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams refreshColumn = new LinearLayout.LayoutParams(dp(context, 90), -2);
            refreshColumn.leftMargin = dp(context, 4);
            controls.addView(refresh, refreshColumn);
            addView(controls);
            status = label(context, "", 12);
            addView(status);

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
            View divider = new View(context);
            divider.setBackgroundColor(Color.rgb(75, 78, 82));
            LinearLayout.LayoutParams dividerLayout = new LinearLayout.LayoutParams(-1, dp(context, 1));
            dividerLayout.topMargin = dp(context, 4);
            addView(divider, dividerLayout);
            LinearLayout.LayoutParams bodyLayout = new LinearLayout.LayoutParams(-1, 0, 1);
            bodyLayout.topMargin = dp(context, 4);
            addView(body, bodyLayout);
            body.setVisibility(GONE);

            selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    showMember((GameProficiency.Member) parent.getItemAtPosition(position));
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {
                    details.removeAllViews();
                    combatArts.removeAllViews();
                    classDetails.removeAllViews();
                    battleEffects.setText("");
                }
            });
            refresh.setOnClickListener(view -> refresh());
            Handler handler = new Handler(Looper.getMainLooper());
            Runnable updateEffects = new Runnable() {
                @Override public void run() {
                    if (battleEffects.isShown()) showBattleEffects();
                    handler.postDelayed(this, 750);
                }
            };
            addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) { handler.post(updateEffects); }
                @Override public void onViewDetachedFromWindow(View view) { handler.removeCallbacks(updateEffects); }
            });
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
            classDetails.removeAllViews();
            battleEffects.setText("");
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
            TextView measure = label(getContext(), "", 13);
            measure.setTypeface(null, Typeface.BOLD);
            int nameWidth = dp(getContext(), 144);
            for (GameProficiency.Member member : members) {
                int needed = dp(getContext(), 28) + (int) Math.ceil(measure.getPaint().measureText(member.name));
                nameWidth = Math.max(nameWidth, needed);
            }
            ViewGroup.LayoutParams nameColumn = selector.getLayoutParams();
            nameColumn.width = Math.min(nameWidth, dp(getContext(), 175));
            selector.setLayoutParams(nameColumn);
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
            Context context = getContext();
            classDetails.removeAllViews();
            TextView className = label(context, member.job == null ? "—" : member.job.name, 12);
            className.setGravity(Gravity.CENTER_VERTICAL);
            className.setMaxLines(2);
            className.setEllipsize(TextUtils.TruncateAt.END);
            className.setTypeface(null, Typeface.NORMAL);
            classDetails.addView(className, new LinearLayout.LayoutParams(-1, -2));
            if (member.job != null) {
                for (String bonus : member.job.bonuses) {
                    TextView line = label(context, bonus, 12);
                    line.setTextColor(MUTED_TEXT);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    classDetails.addView(line, new LinearLayout.LayoutParams(-1, -2));
                }
            }
            classScroll.scrollTo(0, 0);
            classScroll.post(() -> classScroll.scrollTo(0, 0));
            render(details, combatArts, member);
            scroll.scrollTo(0, 0);
            combatScroll.scrollTo(0, 0);
            ((ScrollView) battleEffects.getParent()).scrollTo(0, 0);
            showBattleEffects();
        }

        private void showBattleEffects() {
            Object selected = selector.getSelectedItem();
            if (!(selected instanceof GameProficiency.Member) || !selector.isEnabled()) return;
            String text;
            try {
                List<String> effects = GameProficiency.battleStatuses(loader, ((GameProficiency.Member) selected).id);
                text = effects.isEmpty() ? "Outside battle" : TextUtils.join("\n", effects);
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                text = "Battle effects unavailable";
            }
            if (!text.contentEquals(battleEffects.getText())) battleEffects.setText(text);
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
        panel.addView(help(context, "Battle Turbo and Field Dash affect the game's high-speed modes."));
        SpeedSlider game = new SpeedSlider(panel, settings, Setting.GAME_SPEED, "Game Speed");
        game.onChange = () -> {
            battle.refreshLabel();
            field.refreshLabel();
        };
        panel.addView(help(context, "Totals use the game's normal speed as 1x. Game Speed stacks with both high-speed modes. All three settings are saved."));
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
            boolean gameReset = game.update(Setting.GAME_SPEED.defaultValue);
            speedStatus.setText(battleReset && fieldReset && gameReset ? "" : "Some defaults could not be restored.");
        });
        return pageScroll(panel);
    }

    private static final class SpeedSlider {
        private final OverlaySettings settings;
        private final Setting setting;
        private final String name;
        private final TextView value;
        private final SeekBar slider;
        private Runnable onChange = () -> {};

        SpeedSlider(LinearLayout panel, OverlaySettings settings, Setting setting, String name) {
            this.settings = settings;
            this.setting = setting;
            this.name = name;
            Context context = panel.getContext();
            int current = settings.current(setting);
            value = label(context, display(current), 14);
            value.setTextColor(ACCENT_TEXT);
            value.setTypeface(null, Typeface.BOLD);
            slider = new SeekBar(context);
            slider.setContentDescription(name);
            slider.setMax(40);
            slider.setProgress(current - 10);
            LinearLayout.LayoutParams valueLayout = new LinearLayout.LayoutParams(-1, -2);
            valueLayout.topMargin = dp(context, 9);
            panel.addView(value, valueLayout);
            panel.addView(slider, new LinearLayout.LayoutParams(-1, -2));
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (fromUser) update(progress + 10);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }

        boolean update(int speed) {
            try {
                settings.apply(setting, speed);
                slider.setProgress(speed - 10);
                refreshLabel();
                onChange.run();
                return true;
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                int current = settings.current(setting);
                slider.setProgress(current - 10);
                value.setText(display(current) + (current == speed ? " (could not save)" : " (could not change)"));
                return false;
            }
        }

        private void refreshLabel() {
            value.setText(display(settings.current(setting)));
        }

        private String display(int speed) {
            if (setting == Setting.GAME_SPEED) return String.format(Locale.US, "%s   %.1fx", name, speed / 10.0);
            double total = speed * settings.current(Setting.GAME_SPEED) / 50.0;
            return String.format(Locale.US, "%s   %.1fx   (%sx total)", name, speed / 10.0,
                    java.math.BigDecimal.valueOf(total).stripTrailingZeros().toPlainString());
        }
    }


    private static ScrollView enemyHealthView(Context context, OverlaySettings settings, ClassLoader loader) {
        int rowHeight = dp(context, 26);
        ScrollView viewport = new ScrollView(context);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        viewport.addView(list, new ScrollView.LayoutParams(-1, -2));
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable snap = () -> viewport.scrollTo(0, Math.round((float) viewport.getScrollY() / rowHeight) * rowHeight);
        viewport.setOnTouchListener((view, event) -> {
            if (list.getChildCount() > 1 && event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                viewport.getParent().requestDisallowInterceptTouchEvent(true);
                handler.removeCallbacks(snap);
            }
            return false;
        });
        int[] lastY = {0};
        android.view.ViewTreeObserver.OnScrollChangedListener snapRows = () -> {
            int y = viewport.getScrollY();
            if (lastY[0] == y) return;
            lastY[0] = y;
            handler.removeCallbacks(snap);
            handler.postDelayed(snap, 160);
        };
        Runnable poll = new Runnable() {
            @Override public void run() {
                if (viewport.isShown()) {
                    List<String> rows;
                    try {
                        rows = settings.isInBattle() ? GameProficiency.enemyHealth(loader)
                                : java.util.Collections.singletonList("—");
                        if (rows.isEmpty()) rows = java.util.Collections.singletonList("Waiting for enemies…");
                    } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                        rows = java.util.Collections.singletonList("HP unavailable");
                    }
                    while (list.getChildCount() > rows.size()) list.removeViewAt(list.getChildCount() - 1);
                    while (list.getChildCount() < rows.size()) {
                        TextView row = label(context, "", 12);
                        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                        row.setSingleLine(true);
                        row.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                        row.setPadding(0, 0, dp(context, 16), 0);
                        list.addView(row, new LinearLayout.LayoutParams(-1, rowHeight));
                    }
                    for (int i = 0; i < rows.size(); i++) {
                        TextView row = (TextView) list.getChildAt(i);
                        if (!rows.get(i).contentEquals(row.getText())) row.setText(rows.get(i));
                    }
                    viewport.setVerticalScrollBarEnabled(rows.size() > 1);
                    if (rows.size() == 1) viewport.scrollTo(0, 0);
                }
                handler.postDelayed(this, 750);
            }
        };
        viewport.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                viewport.getViewTreeObserver().addOnScrollChangedListener(snapRows);
                handler.post(poll);
            }
            @Override public void onViewDetachedFromWindow(View view) {
                viewport.getViewTreeObserver().removeOnScrollChangedListener(snapRows);
                handler.removeCallbacks(poll);
                handler.removeCallbacks(snap);
            }
        });
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(0, rowHeight, 1);
        bounds.leftMargin = dp(context, 32);
        viewport.setLayoutParams(bounds);
        return viewport;
    }

    private static void addEnemySlider(LinearLayout panel, OverlaySettings settings, Setting setting,
            String title, int maxTenths, View liveHealth) {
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
                if (setting == Setting.ENEMY_ATTACK && settings.trainingEmergency()) return;
                if (setting == Setting.ENEMY_HP && settings.isInBattle()) {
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
        if (setting == Setting.ENEMY_ATTACK) {
            Handler handler = new Handler(Looper.getMainLooper());
            Runnable poll = new Runnable() {
                private boolean wasEmergency;
                @Override public void run() {
                    try {
                        if (slider.isShown()) {
                            boolean active = settings.trainingEmergency();
                            if (active) {
                                slider.setEnabled(false);
                                slider.setProgress(0);
                                multiplier.setText(title + "   0.1x");
                                status.setText("Emergency protection · restores "
                                        + scale(settings.current(setting)) + "x when danger passes.");
                                status.setVisibility(View.VISIBLE);
                            } else if (wasEmergency) {
                                slider.setEnabled(true);
                                int saved = settings.current(setting);
                                slider.setProgress(saved - 1);
                                multiplier.setText(title + "   " + scale(saved) + "x");
                                status.setVisibility(View.GONE);
                            }
                            wasEmergency = active;
                        }
                    } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                        android.util.Log.w("TLRTraining", "Could not read emergency protection", failure);
                    }
                    handler.postDelayed(this, 500);
                }
            };
            slider.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) { handler.post(poll); }
                @Override public void onViewDetachedFromWindow(View view) { handler.removeCallbacks(poll); }
            });
        }
        if (liveHealth == null) {
            panel.addView(multiplier);
        } else {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(multiplier);
            row.addView(liveHealth);
            panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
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
                text.setTypeface(null, Typeface.BOLD);
                text.setPadding(0, 0, 0, 0);
                text.setTextColor(Color.WHITE);
                text.setTextSize(13);
                text.setSingleLine(true);
                text.setEllipsize(TextUtils.TruncateAt.END);
                return text;
            }

            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView text = (TextView) super.getDropDownView(position, convertView, parent);
                GameProficiency.Member member = getItem(position);
                SpannableString detail = new SpannableString(member.name + "  ·  Awakened: " + member.awakening
                        + "  ·  Focus: " + member.focus);
                detail.setSpan(new StyleSpan(Typeface.BOLD), 0, member.name.length(), 0);
                detail.setSpan(new ForegroundColorSpan(member.active
                        ? Color.rgb(178, 223, 190) : Color.rgb(233, 224, 169)), 0, member.name.length(), 0);
                text.setText(detail);
                text.setBackgroundColor(Color.rgb(38, 46, 60));
                text.setTextColor(Color.WHITE);
                text.setTextSize(13);
                return text;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private static Button button(Context context, String text) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(12);
        return button;
    }

    private static Button footerButton(Context context, String text) {
        return footerButton(context, text, Color.WHITE, Color.rgb(0, 95, 169));
    }

    private static Button footerButton(Context context, String text, int foreground, int fill) {
        Button button = button(context, text);
        button.setTextColor(foreground);
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(context, 5));
        button.setBackground(background);
        button.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        button.setMinWidth(dp(context, 72));
        button.setMinimumWidth(dp(context, 72));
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
