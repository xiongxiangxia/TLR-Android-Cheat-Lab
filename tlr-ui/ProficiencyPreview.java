package tlr.preview;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.lang.reflect.Method;
import java.util.Arrays;

/** Layout preview for the RMS menu. It intentionally does not read or write game state. */
public final class ProficiencyPreview {
    private ProficiencyPreview() {}

    private static final long HP_SETTING = 0x7DFEF80L;
    private static final long IN_BATTLE = 0x857DBE4L;
    private static final String UE4 = "libUE4.so";
    private static final int[] HP_VALUES = {
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100
    };

    private static final String[][] GROUPS = {
        {"法术", "突击", "狙击", "工作", "救助", "战略", "战术"},
        {"道具技能", "草药", "药水", "膏药", "炸药", "魔片", "陷阱"},
        {"武器类别", "剑", "刀", "斧", "锤", "枪", "杖"},
        {"持法", "单手持", "单手武器双手持", "双手武器", "两手两刀", "双手武器双持", "四手四刀"}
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
        tabs.addView(menuTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(proficiencyTab, new LinearLayout.LayoutParams(0, -2, 1));
        tabs.addView(hpTab, new LinearLayout.LayoutParams(0, -2, 1));
        menu.addView(tabs, Math.min(1, count), new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(28, 33, 43));
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(context, 10);
        panel.setPadding(padding, padding, padding, padding);
        scroll.addView(panel, new ScrollView.LayoutParams(-1, -2));
        menu.addView(scroll, new LinearLayout.LayoutParams(-1,
                Math.min(dp(context, 280), context.getResources().getDisplayMetrics().heightPixels / 2)));
        scroll.setVisibility(View.GONE);

        panel.addView(label(context, "界面测试 · 以下为示例数据", 14));
        Button active = button(context, "示例角色 A（出战）");
        Button reserve = button(context, "示例角色 B（板凳）");
        panel.addView(active, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(reserve, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        panel.addView(details, new LinearLayout.LayoutParams(-1, -2));
        render(details, 0);
        active.setOnClickListener(view -> render(details, 0));
        reserve.setOnClickListener(view -> render(details, 1));

        View hpPage = buildHpPage(context, rmsLoader);
        hpPage.setVisibility(View.GONE);
        menu.addView(hpPage, new LinearLayout.LayoutParams(-1, -2));
        proficiencyTab.setOnClickListener(view -> showPage(original, visibility, scroll, hpPage, 1));
        hpTab.setOnClickListener(view -> showPage(original, visibility, scroll, hpPage, 2));
        menuTab.setOnClickListener(view -> showPage(original, visibility, scroll, hpPage, 0));
    }

    private static void showPage(View[] original, int[] visibility, View proficiency, View hp, int page) {
        boolean originalShown = proficiency.getVisibility() != View.VISIBLE && hp.getVisibility() != View.VISIBLE;
        for (int i = 1; i < original.length; i++) {
            if (originalShown && page != 0) visibility[i] = original[i].getVisibility();
            if (!originalShown || page != 0) original[i].setVisibility(page == 0 ? visibility[i] : View.GONE);
        }
        proficiency.setVisibility(page == 1 ? View.VISIBLE : View.GONE);
        hp.setVisibility(page == 2 ? View.VISIBLE : View.GONE);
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

    private static void render(LinearLayout details, int role) {
        details.removeAllViews();
        Context context = details.getContext();
        details.addView(label(context, role == 0 ? "当前查看：示例角色 A" : "当前查看：示例角色 B", 14));
        for (String[] group : GROUPS) {
            TextView heading = label(context, group[0], 16);
            heading.setPadding(0, dp(context, 8), 0, dp(context, 4));
            details.addView(heading);
            for (int i = 1; i < group.length; i++) {
                details.addView(label(context, group[i] + "   Lv. " + ((i + role * 2) % 6 + 1), 14));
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
