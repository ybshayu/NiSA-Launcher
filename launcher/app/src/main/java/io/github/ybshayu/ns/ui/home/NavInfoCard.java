package io.github.ybshayu.ns.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.Heading;
import io.github.ybshayu.ns.ui.IconAssets;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.IconView;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

/**
 * v1.1.0：信息页的导航信息卡（照用户提供的 高德车机版竖向导航卡 复刻）。
 *
 * <p>信息页专用，<b>卡片页的 {@link NavZone} 版式一个像素都没动</b>。
 *
 * <p>版式（自上而下，与参考图一一对应）：
 * <pre>
 *   顶行    「导航中」蓝标签 + 右上天气（接管原来被卡挡住的那块天气）
 *   徽章行  红圈当前车速（超速时白边闪烁） / 绿胶囊红灯倒计时 / 白圈限速
 *   车道行  蓝底白箭头方块，推荐车道用项目自己的推荐色
 *   路名行  当前路名 + 右侧「↑ 车头 北」
 *   蓝块    转向箭头 + 到下一动作的距离 + 下一段路名
 *   路况条  13011 各段（复用 {@link TmcBarView}）
 *   剩余行  剩余里程 / 剩余时间 / 到达时刻
 *   底行    电子眼距离 / 红绿灯倒计时（项目拿不到「红绿灯总数」，只显示读秒）
 * </pre>
 *
 * <p>尺寸全部写 1280×720 设计空间的值，由 {@code ScalingRoot} 统一放大（1600×900 时 ×1.25）。
 */
public class NavInfoCard extends FrameLayout {

    public interface Listener {
        void onOpenNav();
    }

    /* ---------- 尺寸（设计空间 1280×720） ---------- */
    /** 卡宽（设计像素）。
     *  <p>⚠️ 必须由外部显式给宽：卡内每行都是 MATCH_PARENT，用 WRAP_CONTENT 会被
     *  撑满整屏（实测 1600 宽全屏，2026-12-16）。 */
    public static final int CARD_W = 348;

    private static final int PAD_H = 13, PAD_V = 11;
    private static final int TS_TAG = 14;
    private static final int TS_BADGE = 40;
    /** v1.0.6：车速圆牌里的「km/h」小字。 */
    private static final int TS_UNIT_SPD = 13;
    private static final int TS_ROAD = 27;
    private static final int TS_DIR = 15;
    private static final int TS_NUM = 38;
    private static final int TS_UNIT = 18;
    private static final int TS_BROAD = 17;
    private static final int TS_REMAIN = 22;
    private static final int TS_ARRIVE = 18;
    private static final int TS_PILL = 17;

    /* ---------- 配色（参考图的高德深蓝导航卡） ---------- */
    private static final int CARD_TOP = 0xFF123A72, CARD_BOT = 0xFF081F42;
    private static final int TAG_BG = 0xFF1F6FEB;
    private static final int C_RED = 0xFFE03A2C;
    /** 车速徽章「没超速」的配色：白底蓝字（用户 2026-12-16 指定）。 */
    private static final int C_SPEED_WHITE = 0xFFF4F5F7;
    private static final int C_SPEED_BLUE = 0xFF1F6FEB;
    private static final int C_GREEN = 0xFF2EA34F;
    private static final int C_LANE = 0xFF1B62D6;
    private static final int BLK_TOP = 0xFF2B7CF2, BLK_BOT = 0xFF1660DD;
    private static final int T_GREY = 0xFFA8BDD8;
    private static final int T_GREY2 = 0xFF9FB6D4;
    private static final int PILL_BG = 0x4D000000;
    private static final int PILL_BD = 0x26FFFFFF;

    private final TextView navTag, weatherTxt;
    private final FrameLayout redWrap;
    private final GradientDrawable redBg;
    private final TextView redNum;
    private final TextView whiteTag;
    /** v1.0.5：红绿灯读秒 —— 与信息页同一套胶囊样式（渐变底 + 白灯点 + 白数字 + 红灯/绿灯小字）。 */
    private final LampSlotView lampSlot;
    private final LinearLayout laneRow;
    private final TextView roadName, dirTxt;
    private final LinearLayout blueBlock;
    private final ImageView blueIcon;
    private final TextView blueNum, blueUnit, blueRoad;
    private final TmcBarView tmc;
    private final LinearLayout remainRow, bottomRow, camPill, lampPill;
    private final TextView kmTxt, minTxt, arrTxt, camTxt, lampTxt;
    private final IconView camIcon;

    private Listener listener;
    private boolean navEnabled = true;
    private boolean speeding;
    private ValueAnimator pulseAnim;
    /** v1.0.5：卡片渐变底，透明度可调时重设颜色。 */
    private GradientDrawable cardBg;
    /** v1.0.6：车速圆牌里的「km/h」小字（跟随数字变色）。 */
    private final TextView speedUnit;

    private int lastLaneCount = -1;
    private boolean[] lastLaneAdv = new boolean[0];
    private int[] lastLaneIcons = new int[0];
    private int lastTmcHash = Integer.MIN_VALUE;

    public NavInfoCard(Context c) {
        super(c);

        /* v1.0.5：大卡底色改成信息页同款玻璃底（深色 card() 按不透明度缩放 + CARD_BD 描边），
         * 不再用原来的蓝色竖向渐变（CARD_TOP → CARD_BOT）。圆角和内边距不动。 */
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(10);
        bg.setColor(Palette.navCard());
        bg.setStroke(1, Palette.CARD_BD);
        cardBg = bg;
        setBackground(bg);
        setPadding(PAD_H, PAD_V, PAD_H, PAD_V);
        setClickable(true);
        setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onOpenNav();
            }
        });

        LinearLayout col = Ui.col(c);
        addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        /* ================= 顶行：导航中标签 + 天气 ================= */
        LinearLayout top = Ui.row(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        navTag = Ui.text(c, "导航中", TS_TAG, 0xFFFFFFFF, false);
        navTag.setBackground(Ui.glass(4, TAG_BG, 0));
        navTag.setPadding(9, 3, 9, 3);
        top.addView(navTag);
        top.addView(Ui.spacer(c), Ui.lpm(0, 1, 1f, 0, 0, 0, 0));
        weatherTxt = Ui.text(c, "", TS_TAG, 0xFFFFFFFF, false);
        top.addView(weatherTxt);
        col.addView(top, Ui.lpm(LayoutParams.MATCH_PARENT, 21, 0, 0, 0, 0, 8));

        /* ================= 徽章行：车速 / 红灯读秒 / 限速 ================= */
        LinearLayout badges = Ui.row(c);
        badges.setGravity(Gravity.CENTER_VERTICAL);

        redWrap = Ui.frame(c);
        redBg = new GradientDrawable();
        redBg.setShape(GradientDrawable.OVAL);
        /* 默认是「没超速」的样式：白底蓝字 + 一圈蓝描边（超速后由 setSpeedStyle 切白底红字）。 */
        redBg.setColor(C_SPEED_WHITE);
        redBg.setStroke(6, C_SPEED_BLUE);
        redWrap.setBackground(redBg);
        redNum = Ui.text(c, "—", TS_BADGE, C_SPEED_BLUE, true);
        redNum.setGravity(Gravity.CENTER);
        /* v1.0.6：按用户给的参考图，数字下方补一行「km/h」小字。 */
        LinearLayout spdCol = Ui.col(c);
        spdCol.setGravity(Gravity.CENTER);
        redNum.setIncludeFontPadding(false);
        /* 数字单独下移一点，下方「km/h」小字位置保持不动（列边距改动会把单位一起带走）。 */
        redNum.setTranslationY(5f);
        spdCol.addView(redNum, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0f, 0, 7, 0, 0));
        speedUnit = Ui.text(c, "km/h", TS_UNIT_SPD, C_SPEED_BLUE, false);
        speedUnit.setGravity(Gravity.CENTER);
        speedUnit.setIncludeFontPadding(false);
        spdCol.addView(speedUnit, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0f, 0, 3, 0, 0));
        redWrap.addView(spdCol, new LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT));
        /* v1.0.6：三格统一成信息页的尺寸（圆牌 78 → 88，描边 5 → 6，字号 32 → 40）。 */
        badges.addView(redWrap, Ui.lpm(88, 88, 0, 0, 0, 0, 0));

        /* v1.0.5：红绿灯读秒统一成信息页那套胶囊（LampSlotView 自绘），
         * 取代原来的「绿色圆角块 + ↑ 数字」文字块。 */
        lampSlot = new LampSlotView(c);
        /* v1.0.6：槽位从 92×78 放大到 100×88（与信息页同宽同高），ratio 0.80 →
         * 胶囊约 94×70，正好等于信息页的 94×69。 */
        lampSlot.setPillHeightRatio(0.80f);
        lampSlot.setVisibility(GONE);
        badges.addView(lampSlot, Ui.lpm(100, 88, 0, 10, 0, 0, 0));

        /* 限速徽章做成国标限速牌的样子（用户 2026-12-16 给图）：白底 + 粗红环 + 黑字。 */
        whiteTag = Ui.text(c, "—", TS_BADGE, 0xFF141414, true);
        GradientDrawable wbg = new GradientDrawable();
        wbg.setShape(GradientDrawable.OVAL);
        wbg.setColor(0xFFFFFFFF);
        wbg.setStroke(8, C_RED);
        whiteTag.setBackground(wbg);
        whiteTag.setGravity(Gravity.CENTER);
        badges.addView(whiteTag, Ui.lpm(88, 88, 0, 10, 0, 0, 0));

        /* 卡片收窄后，徽章行改为在卡内水平居中（不在左侧堆着、右侧留白）。 */
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, 88);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        /* v1.0.6：三格放大后卡高多出 10，六处竖向间距各收一点，卡片总高回到原值。 */
        blp.bottomMargin = 9;
        col.addView(badges, blp);

        /* ================= 车道行 =================
         * 连体长条样式（参考高德车道条）：整条一个圆角蓝底，车道之间用细竖线分隔，
         * 不再是每车道一个独立小方块。宽度按车道数自适应，最多占满卡片内容宽。 */
        laneRow = Ui.row(c);
        laneRow.setGravity(Gravity.CENTER_VERTICAL);
        /* 用户 2026-12-17：车道条底色要和下方蓝色动作块用同一种蓝，改成同一组渐变。 */
        GradientDrawable laneBar = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BLK_TOP, BLK_BOT});
        laneBar.setCornerRadius(12);
        laneRow.setBackground(laneBar);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, 68);
        llp.leftMargin = 4;
        llp.bottomMargin = 10;
        llp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(laneRow, llp);

        /* ================= 路名行 ================= */
        LinearLayout roadRow = Ui.row(c);
        roadRow.setGravity(Gravity.CENTER_VERTICAL);
        roadName = Ui.text(c, "—", TS_ROAD, 0xFFFFFFFF, true);
        roadRow.addView(roadName);
        roadRow.addView(Ui.spacer(c), Ui.lpm(0, 1, 1f, 0, 0, 0, 0));
        dirTxt = Ui.text(c, "", TS_DIR, 0xFFFFFFFF, false);
        roadRow.addView(dirTxt);
        col.addView(roadRow, Ui.lpm(LayoutParams.MATCH_PARENT, 35, 0, 0, 0, 0, 5));

        /* ================= 蓝色动作块 ================= */
        blueBlock = Ui.row(c);
        /* 图标 + 距离 + 路名作为一组在蓝块内整体居中（水平、垂直都居中）。 */
        blueBlock.setGravity(Gravity.CENTER);
        GradientDrawable bbg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BLK_TOP, BLK_BOT});
        bbg.setCornerRadius(6);
        blueBlock.setBackground(bbg);
        blueBlock.setPadding(14, 0, 14, 0);

        blueIcon = new ImageView(c);
        blueIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        blueBlock.addView(blueIcon, Ui.lpm(40, 40, 0, 0, 0, 10, 0));

        LinearLayout bcol = Ui.col(c);
        bcol.setGravity(Gravity.CENTER);
        LinearLayout numRow = Ui.row(c);
        numRow.setBaselineAligned(true);
        blueNum = Ui.text(c, "", TS_NUM, 0xFFFFFFFF, true);
        numRow.addView(blueNum);
        blueUnit = Ui.text(c, "", TS_UNIT, 0xF2FFFFFF, true);
        numRow.addView(blueUnit, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 3, 0, 0, 0));
        /* numRow 必须显式 WRAP_CONTENT：LinearLayout 垂直方向默认给子项 MATCH_PARENT，
         * bcol 又是 WRAP_CONTENT 时会把这一行压到路名的宽度，数字被裁成半截。 */
        bcol.addView(numRow, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));
        blueRoad = Ui.text(c, "", TS_BROAD, 0xF2FFFFFF, false);
        blueRoad.setSingleLine(true);
        blueRoad.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bcol.addView(blueRoad, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, -3, 0, 0));
        blueBlock.addView(bcol, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));
        col.addView(blueBlock, Ui.lpm(LayoutParams.MATCH_PARENT, 84, 0, 0, 0, 0, 8));

        /* ================= 路况条 ================= */
        tmc = new TmcBarView(c);
        col.addView(tmc, Ui.lpm(LayoutParams.MATCH_PARENT, 10, 0, 0, 0, 0, 7));

        /* ================= 剩余里程 / 时间 / 到达 ================= */
        remainRow = Ui.row(c);
        remainRow.setGravity(Gravity.CENTER_VERTICAL);
        kmTxt = Ui.text(c, "", TS_REMAIN, 0xFFFFFFFF, true);
        minTxt = Ui.text(c, "", TS_REMAIN, 0xFF4ADE80, true);
        arrTxt = Ui.text(c, "", TS_ARRIVE, 0xFFFFFFFF, true);
        remainRow.addView(kmTxt);
        remainRow.addView(minTxt, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 7, 0, 0, 0));
        remainRow.addView(arrTxt, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 7, 0, 0, 0));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, 22);
        rlp.gravity = Gravity.CENTER_HORIZONTAL;
        rlp.bottomMargin = 7;
        col.addView(remainRow, rlp);

        /* ================= 底行：电子眼 / 红绿灯 ================= */
        bottomRow = Ui.row(c);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);

        camPill = Ui.row(c);
        camPill.setGravity(Gravity.CENTER_VERTICAL);
        camPill.setBackground(Ui.glass(17, PILL_BG, PILL_BD));
        camPill.setPadding(11, 0, 14, 0);
        camIcon = Ui.icon(c, IconPaths.EYE_GENERIC, 16, 0xFFFFFFFF);
        camPill.addView(camIcon, Ui.lpm(16, 16, 0, 0, 0, 6, 0));
        camTxt = Ui.text(c, "", TS_PILL, 0xFFFFFFFF, true);
        camPill.addView(camTxt);
        bottomRow.addView(camPill, Ui.lpm(LayoutParams.WRAP_CONTENT, 34, 0, 0, 0, 0, 0));

        bottomRow.addView(Ui.spacer(c), Ui.lpm(0, 1, 1f, 0, 0, 0, 0));

        lampPill = Ui.row(c);
        lampPill.setGravity(Gravity.CENTER_VERTICAL);
        lampPill.setBackground(Ui.glass(17, PILL_BG, PILL_BD));
        lampPill.setPadding(11, 0, 14, 0);
        lampPill.addView(new Lamp3(c), Ui.lpm(15, 18, 0, 0, 0, 6, 0));
        lampTxt = Ui.text(c, "", TS_PILL, 0xFFFFFFFF, true);
        lampPill.addView(lampTxt);
        bottomRow.addView(lampPill, Ui.lpm(LayoutParams.WRAP_CONTENT, 34, 0, 0, 0, 0, 0));

        col.addView(bottomRow, Ui.lpm(LayoutParams.MATCH_PARENT, 34, 0, 0, 0, 0, 0));
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** v1.0.5：设置页改了「导航卡不透明度」，重设卡片底色。 */
    public void applyNavAlpha() {
        if (cardBg == null) return;
        cardBg.setColor(Palette.navCard());
        invalidate();
    }

    /** 设置页「信息页显示导航信息」开关。 */
    public void setNavEnabled(boolean on) {
        navEnabled = on;
        if (!on) {
            setSpeedStyle(false);
            setVisibility(GONE);
        }
    }

    /**
     * @param vis {@link NavZone#lastVisibility()}：-1 隐藏 / 0 陈旧 / 1 新鲜
     */
    public void update(DataHub hub, int vis) {
        if (!navEnabled || vis < 0) {
            setSpeedStyle(false);
            setVisibility(GONE);
            return;
        }
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
        setAlpha(vis == 0 ? 0.72f : 1f);

        DataHub.Guide g = hub.guide;
        boolean nav = hub.navigating();

        /* ---- 顶行 ---- */
        Ui.setText(navTag, nav ? "导航中" : "巡航中");
        DataHub.Weather w = hub.weather;
        if (w != null && w.usable()) {
            StringBuilder sb = new StringBuilder().append(w.temp).append('°');
            if (w.text != null && w.text.length() > 0) sb.append(' ').append(w.text);
            Ui.setText(weatherTxt, sb.toString());
        } else {
            Ui.setText(weatherTxt, "");
        }

        /* ---- 徽章：当前车速（总线优先，回落到高德）/ 红灯读秒 / 限速 ---- */
        int spd = hub.car.speed >= 0 ? hub.car.speed : g.curSpeed;
        Ui.setText(redNum, spd >= 0 ? String.valueOf(spd) : "—");
        int lim = g.limitedSpeed;
        Ui.setText(whiteTag, lim > 0 ? String.valueOf(lim) : "—");
        setSpeedStyle(lim > 0 && spd > lim);

        if (hub.tlVisible()) {
            lampSlot.setVisibility(VISIBLE);
            /* 与信息页同源：status 1 = 红灯，其余按绿灯处理（见 DataHub.TrafficLight）。 */
            lampSlot.setLamp(hub.tl.status == 1, hub.tl.leftNow());
        } else {
            lampSlot.setVisibility(GONE);
        }

        /* ---- 车道 ---- */
        updateLanes(hub);

        /* ---- 路名 + 车头方位 ---- */
        String cur = n(g.curRoad);
        if (!nav && g.cruiseRoadFresh() && n(g.cruiseRoad).length() > 0) cur = n(g.cruiseRoad);
        Ui.setText(roadName, cur.length() > 0 ? cur : "—");
        float bearing = Heading.bearing();
        if (bearing >= 0f) {
            String[] dirs = {"北", "东北", "东", "东南", "南", "西南", "西", "西北"};
            int idx = Math.round(bearing / 45f) % 8;
            Ui.setText(dirTxt, "↑ 车头 " + dirs[idx]);
        } else {
            Ui.setText(dirTxt, "");
        }

        /* ---- 蓝色动作块 ---- */
        updateBlueBlock(g, nav);

        /* ---- 路况条 ---- */
        updateTmc(hub, nav);

        /* ---- 剩余里程 / 时间 / 到达 ---- */
        if (g.routeRemainDis > 0) {
            remainRow.setVisibility(VISIBLE);
            Ui.setText(kmTxt, fmtDis(g.routeRemainDis));
            boolean hasTime = g.routeRemainTime > 0;
            Ui.setText(minTxt, hasTime ? Math.max(1, g.routeRemainTime / 60) + "分钟" : "");
            Ui.setText(arrTxt, hasTime ? arriveAt(g.routeRemainTime) + " 到达" : "");
            minTxt.setVisibility(hasTime ? VISIBLE : GONE);
            arrTxt.setVisibility(hasTime ? VISIBLE : GONE);
        } else {
            remainRow.setVisibility(GONE);
        }

        /* ---- 底行 ---- */
        boolean cam = hub.driving() && g.cameraFresh();
        if (cam) {
            camPill.setVisibility(VISIBLE);
            applyCamIcon(g);
            Ui.setText(camTxt, cameraLabel(g));
        } else {
            camPill.setVisibility(GONE);
        }
        if (hub.tlVisible()) {
            lampPill.setVisibility(VISIBLE);
            Ui.setText(lampTxt, Math.max(0, hub.tl.leftNow()) + " 秒");
        } else {
            lampPill.setVisibility(GONE);
        }
        bottomRow.setVisibility(cam || hub.tlVisible() ? VISIBLE : GONE);
    }

    private void updateBlueBlock(DataHub.Guide g, boolean nav) {
        if (!nav) {
            blueBlock.setVisibility(GONE);
            return;
        }
        blueBlock.setVisibility(VISIBLE);
        if (g.icon == 15) {
            /* 即将到达：箭头换成终点，数字让位给「到达」 */
            blueIcon.setImageBitmap(null);
            blueIcon.setImageResource(IconAssets.hero(9));
            Ui.setText(blueNum, "");
            Ui.setText(blueUnit, "");
            Ui.setText(blueRoad, "即将到达 " + n(g.nextRoad));
            return;
        }
        int navI = g.newIcon >= 0 ? g.newIcon : g.icon;
        int rb = IconAssets.roundabout(navI, g.roundaboutNum);
        if (rb != 0) {
            blueIcon.setImageResource(0);
            blueIcon.setImageBitmap(io.github.ybshayu.ns.ui.RoundaboutPainter.bitmap(
                    g.roundaboutNum, 60, 0xFFFFFFFF));
        } else {
            blueIcon.setImageBitmap(null);
            blueIcon.setImageResource(IconAssets.hero(navI));
        }

        int d = g.segRemainDis;
        if (d >= 1000) {
            Ui.setText(blueNum, String.format(Locale.US, "%.1f", d / 1000f));
            Ui.setText(blueUnit, "km");
        } else if (d > 0) {
            Ui.setText(blueNum, String.valueOf(d));
            Ui.setText(blueUnit, "m");
        } else {
            Ui.setText(blueNum, "");
            Ui.setText(blueUnit, "");
        }
        Ui.setText(blueRoad, n(g.nextRoad));
    }

    private void updateLanes(DataHub hub) {
        DataHub.Lane[] lanes = hub.lanes;
        if (!hub.laneVisible()) {
            laneRow.setVisibility(GONE);
            lastLaneCount = -1;
            return;
        }
        laneRow.setVisibility(VISIBLE);
        int n = Math.min(8, lanes.length);

        boolean changed = n != lastLaneCount;
        if (!changed) {
            for (int i = 0; i < n; i++) {
                if (lanes[i].backIcon != lastLaneIcons[i]
                        || lanes[i].advised != lastLaneAdv[i]) {
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            lastLaneCount = n;
            lastLaneIcons = new int[n];
            lastLaneAdv = new boolean[n];
            laneRow.removeAllViews();
            /* 每格宽 74，车道多了就把格宽压下来，保证整条不超过卡片内容宽（CARD_W-2*PAD_H）。 */
            int unit = Math.min(84, (CARD_W - PAD_H * 2) / n);
            for (int i = 0; i < n; i++) {
                if (i > 0) {
                    /* 车道之间的细竖线（半透明白），替代原来的方块间隙。 */
                    View sep = new View(getContext());
                    sep.setBackgroundColor(0x3DFFFFFF);
                    laneRow.addView(sep, new LinearLayout.LayoutParams(1, 46));
                }
                FrameLayout cell = Ui.frame(getContext());
                ImageView iv = new ImageView(getContext());
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(56, 56,
                        Gravity.CENTER);
                cell.addView(iv, ilp);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(unit, 68);
                laneRow.addView(cell, clp);

                lastLaneIcons[i] = lanes[i].backIcon;
                lastLaneAdv[i] = lanes[i].advised;
                int laneRes = IconAssets.lane(lanes[i].backIcon);
                if (lanes[i].advised) {
                    /* 推荐车道要"最白"。land_N 本身是白色细线图标，线条抗锯齿后单个像素的
                     * 不透明度最高只有七成左右，单层染白叠在 #1B62D6 蓝底上会透出底色、
                     * 偏成浅蓝白（实测最亮像素 RGB 152,184,237），看着跟蓝底还是一个色系。
                     * 这里同一位图叠 3 层，alpha 按 1-(1-a)^3 复合，0.7 → 0.97，
                     * 线条才真正立成实心纯白（实测 234,241,251）。 */
                    iv.setImageDrawable(laneIcon(laneRes, 0xFFFFFFFF, 3));
                } else {
                    /* 普通车道同样是白色，只降不透明度（55%）把亮度让给推荐车道；
                     * 同样叠两层，否则单层会灰下去而不是"白一点"。 */
                    iv.setImageDrawable(laneIcon(laneRes, 0x8CFFFFFF, 2));
                }
            }
        }
    }

    /** 车道箭头：同一张 land_N 叠 layers 层、统一染 color。
     *  PNG 线条抗锯齿后单像素不透明度只有约七成，叠层可把 alpha 复合推高
     *  （2 层 ≈ 0.81、3 层 ≈ 0.97），避免白色被蓝底压成浅蓝白。 */
    private android.graphics.drawable.Drawable laneIcon(int res, int color, int layers) {
        android.graphics.drawable.Drawable[] ly =
                new android.graphics.drawable.Drawable[layers];
        for (int k = 0; k < layers; k++) {
            ly[k] = getResources().getDrawable(res);
            ly[k].setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        return new android.graphics.drawable.LayerDrawable(ly);
    }

    private void updateTmc(DataHub hub, boolean navigating) {
        DataHub.Tmc t = hub.tmc;
        if (!navigating || !t.fresh() || !t.enabled || t.segs == null || t.segs.length == 0) {
            tmc.hide();
            tmc.setVisibility(GONE);
            lastTmcHash = Integer.MIN_VALUE;
            return;
        }
        int n = t.segs.length;
        int hash = t.residualDis;
        for (int i = 0; i < n; i++) {
            DataHub.TmcSeg seg = t.segs[i];
            hash = hash * 31 + seg.status * 7 + seg.percent * 13 + seg.number;
        }
        if (hash == lastTmcHash) {
            tmc.setVisibility(VISIBLE);
            return;
        }
        lastTmcHash = hash;
        int[] st = new int[n];
        float[] ra = new float[n];
        float sum = 0f;
        for (int i = 0; i < n; i++) {
            DataHub.TmcSeg seg = t.segs[i];
            st[i] = seg.status;
            ra[i] = seg.percent > 0 ? seg.percent : Math.max(1, seg.distance);
            sum += ra[i];
        }
        if (sum <= 0f) {
            tmc.hide();
            tmc.setVisibility(GONE);
            lastTmcHash = Integer.MIN_VALUE;
            return;
        }
        tmc.setVisibility(VISIBLE);
        tmc.setSegments(st, ra, "");
    }

    /* ================= 车速徽章配色 + 超速呼吸 ================= */

    /**
     * 车速徽章按「实际车速 vs 限速」换装（用户 2026-12-16 指定）：
     * <ul>
     *   <li>车速 ≤ 限速（没超）：<b>白底 + 蓝字 + 一圈蓝描边</b>，静态不闪</li>
     *   <li>车速 &gt; 限速（超速）：<b>白底 + 红字 + 红描边</b>，底色白↔浅红、描边 3→7 呼吸</li>
     * </ul>
     *
     * <p>为什么闪烁用底色+描边而不是叠一圈白环：第一版那样做，白环与原有的 3px 边完全重合，
     * 只有 alpha 变化，实测两张截图肉眼分不出。改底色 + 描边宽度才看得见。
     */
    private void setSpeedStyle(boolean over) {
        if (over == speeding) return;
        speeding = over;
        if (over) {
            redNum.setTextColor(C_RED);
            speedUnit.setTextColor(C_RED);
            if (pulseAnim == null) {
                pulseAnim = ValueAnimator.ofFloat(0f, 1f);
                pulseAnim.setDuration(560);
                pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
                pulseAnim.setRepeatMode(ValueAnimator.REVERSE);
                pulseAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator a) {
                        float t = (Float) a.getAnimatedValue();
                        redBg.setColor(io.github.ybshayu.ns.ui.Palette.mix(
                                C_SPEED_WHITE, 0xFFFFD9D3, t));
                        redBg.setStroke(6 + Math.round(6f * t), C_RED);
                    }
                });
            }
            pulseAnim.start();
        } else {
            if (pulseAnim != null) {
                pulseAnim.cancel();
                pulseAnim = null;
            }
            redBg.setStroke(6, C_SPEED_BLUE);
            redBg.setColor(C_SPEED_WHITE);
            redNum.setTextColor(C_SPEED_BLUE);
            speedUnit.setTextColor(C_SPEED_BLUE);
        }
    }

    /* ================= 小工具 ================= */

    private static String cameraLabel(DataHub.Guide g) {
        String d = fmtDis(g.cameraDist);
        String kind;
        if (g.cameraType == 1015) kind = "测速 ";
        else if (g.cameraType == 1017) kind = "监控 ";
        else kind = "电子眼 ";
        return d.length() > 0 ? kind + d : "电子眼";
    }

    /** 按高德 CAMERA_TYPE 换本地电子眼图标；未识别类型回落通用图标。 */
    private void applyCamIcon(DataHub.Guide g) {
        String path;
        if (g.cameraType == 1015) path = IconPaths.EYE_SPEED;
        else if (g.cameraType == 1017) path = IconPaths.EYE_MONITOR;
        else path = IconPaths.EYE_GENERIC;
        camIcon.setPath(path, IconPaths.VB, IconPaths.VB, IconPaths.STROKE);
    }

    private static String fmtDis(int m) {
        if (m <= 0) return "";
        return m >= 1000 ? String.format(Locale.US, "%.1fkm", m / 1000.0) : m + "m";
    }

    private static String arriveAt(int sec) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.SECOND, sec);
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }

    /** 底行那盏三色小灯（参考图底行左侧的图形，项目没有现成图标）。 */
    private static final class Lamp3 extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Lamp3(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w / 2f, r = h * 0.132f;
            float[] cy = {h * 0.22f, h * 0.5f, h * 0.78f};
            int[] col = {0xFFFF5B52, 0xFFFFC000, 0xFF4ADE80};
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.3f, w * 0.10f));
            p.setColor(0xFF4ADE80);
            RectF rf = new RectF(w * 0.17f, h * 0.05f, w * 0.83f, h * 0.95f);
            cv.drawRoundRect(rf, w * 0.24f, w * 0.24f, p);
            p.setStyle(Paint.Style.FILL);
            p.setStrokeWidth(0f);
            for (int i = 0; i < 3; i++) {
                p.setColor(col[i]);
                cv.drawCircle(cx, cy[i], r, p);
            }
        }
    }
}