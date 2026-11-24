package tlr.preview;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.lang.reflect.Method;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** Tabs added to the existing RMS menu. */
public final class ProficiencyPreview {
    private ProficiencyPreview() {}

    private static final long HP_SETTING = 0x7DFEF80L;
    private static final long IN_BATTLE = 0x857DBE4L;
    private static final String UE4 = "libUE4.so";
    private static final int[] HP_VALUES = {
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100
    };

    public static void attach(LinearLayout menu, ClassLoader rmsLoader) {
        Context context = menu.getContext();
        int count = menu.getChildCount();
        View[] original = new View[count];
        int[] visibility = new int[count];
        for (int i = 0; i < count; i++) original[i] = menu.getChildAt(i);

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setMinimumWidth(dp(context, 220));
        Button menuTab = button(context, "原菜单");
        Button proficiencyTab = button(context, "熟练度");
        Button hpTab = button(context, "敌人血量");
        Button encounterTab = button(context, "遇敌");
        tabs.addView(menuTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(proficiencyTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(hpTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(encounterTab, new LinearLayout.LayoutParams(0, -2, 1));
        menu.addView(tabs, Math.min(1, count), new LinearLayout.LayoutParams(-1, -2));

        ProficiencyPage proficiency = new ProficiencyPage(context, rmsLoader);
        proficiency.setVisibility(View.GONE);
        menu.addView(proficiency, new LinearLayout.LayoutParams(-1, -2));

        View hpPage = buildHpPage(context, rmsLoader);
        hpPage.setVisibility(View.GONE);
        menu.addView(hpPage, new LinearLayout.LayoutParams(-1, -2));
        EncounterPage encounter = new EncounterPage(context, rmsLoader);
        encounter.setVisibility(View.GONE);
        menu.addView(encounter, new LinearLayout.LayoutParams(-1, -2));
        proficiencyTab.setOnClickListener(view -> {
            showPage(original, visibility, proficiency, hpPage, encounter, 1);
            proficiency.refresh();
        });
        hpTab.setOnClickListener(view -> showPage(original, visibility, proficiency, hpPage, encounter, 2));
        encounterTab.setOnClickListener(view -> {
            showPage(original, visibility, proficiency, hpPage, encounter, 3);
            encounter.load();
        });
        menuTab.setOnClickListener(view -> showPage(original, visibility, proficiency, hpPage, encounter, 0));
    }

    private static final class EncounterPage extends LinearLayout {
        private final ClassLoader loader;
        private final Spinner selector;
        private final TextView status;
        private boolean loading;
        private int appliedPosition;

        EncounterPage(Context context, ClassLoader loader) {
            super(context);
            this.loader = loader;
            setOrientation(VERTICAL);
            setBackgroundColor(Color.rgb(28, 33, 43));
            int padding = dp(context, 8);
            setPadding(padding, padding, padding, padding);
            selector = new Spinner(context, Spinner.MODE_DROPDOWN);
            selector.setContentDescription("选择遇敌编成");
            selector.setEnabled(false);
            addView(selector, new LinearLayout.LayoutParams(-1, -2));
            status = label(context, "", 13);
            addView(status);
            selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (!selector.isEnabled() || position == appliedPosition) return;
                    EncounterCatalog.Option option = (EncounterCatalog.Option) parent.getItemAtPosition(position);
                    try {
                        EncounterCatalog.apply(loader, option);
                        appliedPosition = position;
                        showStatus(option);
                    } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                        android.util.Log.w("TLREncounter", "Could not apply encounter selection", failure);
                        status.setText("设置失败，请重新选择。");
                        selector.setSelection(appliedPosition);
                    }
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {}
            });
        }

        void load() {
            if (loading || selector.getAdapter() != null) return;
            loading = true;
            status.setText("正在读取怪物列表…");
            new Thread(() -> {
                try {
                    List<EncounterCatalog.Option> options = EncounterCatalog.read(loader);
                    int current = EncounterCatalog.selected(loader);
                    post(() -> showOptions(options, current));
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    android.util.Log.w("TLREncounter", "Could not read encounter catalog", failure);
                    post(() -> {
                        loading = false;
                        status.setText("暂时无法读取怪物列表。读档后再打开此页。");
                    });
                }
            }, "TLR encounter catalog").start();
        }

        private void showOptions(List<EncounterCatalog.Option> options, int current) {
            loading = false;
            ArrayAdapter<EncounterCatalog.Option> adapter = new ArrayAdapter<EncounterCatalog.Option>(
                    getContext(), android.R.layout.simple_spinner_item, options) {
                @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                    TextView text = (TextView) super.getView(position, convertView, parent);
                    text.setTextColor(Color.WHITE);
                    return text;
                }
            };
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            selector.setAdapter(adapter);
            appliedPosition = 0;
            for (int i = 0; i < options.size(); i++) {
                if (options.get(i).formation == current) {
                    appliedPosition = i;
                    break;
                }
            }
            selector.setSelection(appliedPosition);
            selector.setEnabled(true);
            showStatus(options.get(appliedPosition));
        }

        private void showStatus(EncounterCatalog.Option option) {
            status.setText(option.formation < 0 ? "野外遇敌使用原编成"
                    : "已应用 · " + option.name + "（基础编成 " + option.count + " 只）");
        }
    }

    private static final class ProficiencyPage extends LinearLayout {
        private final ClassLoader loader;
        private final Spinner selector;
        private final TextView status;
        private final Button refresh;
        private final ScrollView scroll;
        private final LinearLayout details;

        ProficiencyPage(Context context, ClassLoader loader) {
            super(context);
            this.loader = loader;
            setOrientation(VERTICAL);
            setBackgroundColor(Color.rgb(28, 33, 43));
            int padding = dp(context, 8);
            setPadding(padding, padding, padding, padding);

            LinearLayout controls = new LinearLayout(context);
            selector = new Spinner(context, Spinner.MODE_DROPDOWN);
            selector.setContentDescription("选择角色");
            selector.setEnabled(false);
            refresh = button(context, "刷新");
            controls.addView(selector, new LinearLayout.LayoutParams(0, -2, 1));
            controls.addView(refresh, new LinearLayout.LayoutParams(-2, -2));
            addView(controls);
            status = label(context, "", 13);
            addView(status);

            scroll = new ScrollView(context);
            details = new LinearLayout(context);
            details.setOrientation(VERTICAL);
            scroll.addView(details, new ScrollView.LayoutParams(-1, -2));
            addView(scroll, new LinearLayout.LayoutParams(-1,
                    Math.min(dp(context, 250), context.getResources().getDisplayMetrics().heightPixels / 3)));
            scroll.setVisibility(GONE);

            selector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    render(details, (GameProficiency.Member) parent.getItemAtPosition(position));
                    scroll.scrollTo(0, 0);
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {
                    details.removeAllViews();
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
            status.setText("正在读取队伍…");
            scroll.setVisibility(GONE);
            new Thread(() -> {
                try {
                    List<GameProficiency.Member> members = GameProficiency.read(loader);
                    post(() -> showMembers(members, previous));
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    android.util.Log.w("TLRProficiency", "Could not read party snapshot", failure);
                    post(() -> {
                        status.setText("暂时无法读取队伍。进入游戏或读档后点刷新。");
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
                status.setText("当前没有可显示的队员。");
                return;
            }
            ArrayAdapter<GameProficiency.Member> options = new ArrayAdapter<GameProficiency.Member>(
                    getContext(), android.R.layout.simple_spinner_item, members) {
                @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                    TextView text = (TextView) super.getView(position, convertView, parent);
                    text.setTextColor(Color.WHITE);
                    return text;
                }
            };
            options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            selector.setAdapter(options);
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
            scroll.setVisibility(VISIBLE);
            render(details, members.get(index));
            scroll.scrollTo(0, 0);
        }
    }

    private static void showPage(View[] original, int[] visibility, View proficiency, View hp,
            View encounter, int page) {
        boolean originalShown = proficiency.getVisibility() != View.VISIBLE
                && hp.getVisibility() != View.VISIBLE && encounter.getVisibility() != View.VISIBLE;
        for (int i = 1; i < original.length; i++) {
            if (originalShown && page != 0) visibility[i] = original[i].getVisibility();
            if (!originalShown || page != 0) original[i].setVisibility(page == 0 ? visibility[i] : View.GONE);
        }
        proficiency.setVisibility(page == 1 ? View.VISIBLE : View.GONE);
        hp.setVisibility(page == 2 ? View.VISIBLE : View.GONE);
        encounter.setVisibility(page == 3 ? View.VISIBLE : View.GONE);
    }

    private static View buildHpPage(Context context, ClassLoader rmsLoader) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.rgb(28, 33, 43));
        int padding = dp(context, 10);
        panel.setPadding(padding, padding, padding, padding);

        TextView selected = label(context, "待应用：1 倍", 16);
        TextView applied = label(context, "下场战斗：1 倍", 14);
        SeekBar slider = new SeekBar(context);
        slider.setMax(HP_VALUES.length - 1);
        slider.setProgress(9);
        slider.setContentDescription("敌人血量倍率");
        Button apply = button(context, "应用");
        apply.setEnabled(false);
        final int[] appliedValue = {10};

        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int next = HP_VALUES[progress];
                selected.setText("待应用：" + scale(next) + " 倍");
                apply.setEnabled(next != appliedValue[0]);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        apply.setOnClickListener(view -> {
            int next = HP_VALUES[slider.getProgress()];
            byte[] value = {(byte) next, 0, 0, 0};
            try {
                Class<?> rms = Class.forName("com.fiveplay.mod.RMS.General", false, rmsLoader);
                Method write = rms.getMethod("PD", String.class, long.class, byte[].class);
                Method read = rms.getMethod("GB", String.class, long.class, int.class);
                byte[] battle = (byte[]) read.invoke(null, UE4, IN_BATTLE, 4);
                if (!Arrays.equals(battle, new byte[4])) {
                    applied.setText("战斗中无法应用，请回到地图后再点应用。");
                    return;
                }
                write.invoke(null, UE4, HP_SETTING, value);
                if (!Arrays.equals(value, (byte[]) read.invoke(null, UE4, HP_SETTING, value.length))) {
                    applied.setText("应用失败：无法核对倍率");
                    return;
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                applied.setText("应用失败：修改器未能读取倍率");
                return;
            }
            appliedValue[0] = next;
            applied.setText("已应用 · 下场战斗：" + scale(next) + " 倍");
            apply.setEnabled(false);
        });
        panel.addView(selected);
        panel.addView(slider, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(apply, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(applied);
        panel.addView(label(context, "请在开战前应用。战斗中无法应用。", 12));
        return panel;
    }

    private static String scale(int tenths) {
        return tenths < 10 ? "0." + tenths : String.valueOf(tenths / 10);
    }

    private static void render(LinearLayout details, GameProficiency.Member member) {
        details.removeAllViews();
        if (member == null) return;
        Context context = details.getContext();
        for (int index = 0; index < GameProficiency.LABELS.length; index++) {
            String[] group = GameProficiency.LABELS[index];
            TextView heading = label(context, group[0], 16);
            heading.setPadding(0, dp(context, 8), 0, 0);
            details.addView(heading);
            for (int i = 1; i < group.length; i++) {
                int level = member.levels[index][i - 1];
                details.addView(label(context, group[i] + "   " + (level >= 0 ? "Lv. " + level : "—"), 14));
            }
        }
    }

    private static Button button(Context context, String text) {
        Button button = new Button(context);
        button.setText(text);
        button.setTextSize(13);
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
