package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

/**
 * 左上角「天气 / 时钟」兜底槽位（铺满父容器的透明层，内部两块绝对定位，互斥显示）。
 *
 * <p>v1.0.5：从 {@link NavPanels} 里抽出来，两页各挂一份 ——
 * 卡片主页由导航卡自身是否可见来收放，信息页由导航区左上角的红绿灯卡是否占用来收放，
 * 后者就是用户要求的「导航开启时把这块隐藏，别和红绿灯读秒打架」。
 */
public class WeatherClockBox extends FrameLayout {

    /* ---------- 参考桌面原始坐标（1920×1080 空间）→ 本项目（×2/3） ---------- */
    private static final float S = 2f / 3f;
    private static final int TOP = 60;
    private static final int LEFT_X = (int) (40 * S);              // 27
    private static final int CLOCK_W = (int) (250 * S);            // 167
    private static final int TOP_ROW_Y = TOP + (int) (24 * S);     // 76
    private static final int TS_TIME = (int) (84 * S);             // 56
    private static final int TS_CLOCK_SUB = (int) (34 * S);        // 23

    private final TextView timeText, weekdayText, dateText;
    private final LinearLayout clockBox;
    private final LinearLayout weatherBox;
    private final io.github.ybshayu.ns.ui.IconView weatherIcon;
    private final TextView weatherTemp, weatherText, weatherWind;
    private int lastWeatherCode = -2;
    /** 天气是否可用（不可用时回落到时间/日期）。 */
    private boolean weatherOk;

    public WeatherClockBox(Context c) {
        super(c);

        /* ---- 左上：大时钟（参考桌面: x40 y24 w250，时间 84 + 星期/日期 34）---- */
        clockBox = Ui.col(c);
        timeText = Ui.shadowText(c, "--:--", TS_TIME, Palette.TX, true);
        timeText.setTypeface(timeText.getTypeface(), Typeface.BOLD);
        clockBox.addView(timeText);
        LinearLayout clockSub = Ui.row(c);
        clockSub.setGravity(Gravity.CENTER_VERTICAL);
        weekdayText = Ui.shadowText(c, "周一", TS_CLOCK_SUB, Palette.TX, false);
        clockSub.addView(weekdayText);
        dateText = Ui.shadowText(c, "1月1日", TS_CLOCK_SUB, Palette.TX, false);
        clockSub.addView(dateText, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (18 * S), 0, 0, 0));
        clockBox.addView(clockSub, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (8 * S), 0, 0, 0));
        addView(clockBox, Ui.flpm(CLOCK_W, LinearLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START, LEFT_X, TOP_ROW_Y, 0, 0));

        /* ---- 同一槽位的天气块（与时钟同宽同位置）---- */
        weatherBox = Ui.col(c);
        weatherBox.setVisibility(GONE);
        LinearLayout weatherTop = Ui.row(c);
        weatherTop.setGravity(Gravity.CENTER_VERTICAL);
        weatherIcon = Ui.icon(c, IconPaths.SUN, 40, Palette.AMB);
        weatherTop.addView(weatherIcon, Ui.lp(40, 40));
        weatherTemp = Ui.shadowText(c, "--°", TS_TIME, Palette.TX, true);
        weatherTop.addView(weatherTemp, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (10 * S), 0, 0, 0));
        weatherBox.addView(weatherTop);
        LinearLayout weatherSub = Ui.row(c);
        weatherSub.setGravity(Gravity.CENTER_VERTICAL);
        weatherText = Ui.shadowText(c, "", TS_CLOCK_SUB, Palette.TX, false);
        weatherSub.addView(weatherText);
        weatherWind = Ui.shadowText(c, "", 16, Palette.TX2, false);
        weatherSub.addView(weatherWind, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (12 * S), 0, 0, 0));
        weatherBox.addView(weatherSub, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, (int) (6 * S), 0, 0));
        addView(weatherBox, Ui.flpm(CLOCK_W, LinearLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START, LEFT_X, TOP_ROW_Y, 0, 0));

        applyVis();
    }

    public void setClock(String time, String week, String date) {
        if (time != null && !time.equals(timeText.getText().toString())) timeText.setText(time);
        if (week != null && !week.equals(weekdayText.getText().toString()))
            weekdayText.setText(week);
        if (date != null && !date.equals(dateText.getText().toString()))
            dateText.setText(date);
    }

    /** v1.0.5：改锚点（设计空间坐标）。用户要求天气固定待在 Dock 上方的左下角，
     * 不再因为导航/红绿灯卡占位而让位。 */
    public void setPosition(int x, int y) {
        View[] blocks = {weatherBox, clockBox};
        for (View v : blocks) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            lp.leftMargin = x;
            lp.topMargin = y;
            v.setLayoutParams(lp);
        }
    }

    /** 天气可用时显示天气，不可用回落到时间/日期；两者互斥。 */
    public void setWeather(DataHub.Weather w) {
        boolean ok = w != null && w.usable();
        if (ok) {
            if (lastWeatherCode != w.code) {
                lastWeatherCode = w.code;
                weatherIcon.setPath(IconPaths.weather(w.code),
                        IconPaths.VB, IconPaths.VB, IconPaths.STROKE);
            }
            weatherIcon.setColor(Palette.AMB);
            Ui.setText(weatherTemp, w.temp + "°");
            Ui.setText(weatherText, w.text == null ? "" : w.text);
            StringBuilder wind = new StringBuilder();
            if (w.windDir != null && w.windDir.length() > 0) {
                wind.append(w.windDir);
                if (!w.windDir.endsWith("风")) wind.append("风");
            }
            if (w.windPower != null && w.windPower.length() > 0) {
                if (wind.length() > 0) wind.append(" ");
                wind.append(w.windPower).append("级");
            }
            Ui.setText(weatherWind, wind.toString());
        }
        weatherOk = ok;
        applyVis();
    }

    private void applyVis() {
        setVis(weatherBox, weatherOk);
        setVis(clockBox, !weatherOk);
    }

    private static void setVis(View v, boolean on) {
        int want = on ? VISIBLE : GONE;
        if (v.getVisibility() != want) v.setVisibility(want);
    }
}