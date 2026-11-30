package io.github.ybshayu.ns.ui.minim;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.R;
import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.ui.LanePainterView;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;
import io.github.ybshayu.ns.ui.home.NavCard;

/**
 * 极简模式·导航卡 —— 尺寸与位置对齐原型 v2（minimalism-mode-prototype.html），
 * **图全部换成参考桌面原图**（v1.9.5 起，见 {@link MinimAssets}）：
 *
 * <pre>
 * 卡面      theme_minim_item_nav_bg（浅色天光）/ _drak（深色）
 * 车模      MinimCarView（v2.9.0 起路面移除，车模住弹性空档，昼夜双图）
 * 顶部卡    theme_minim_item_nav_top_bg 圆角 18（白天 80% 白 / 夜间 8% 白）
 *   转向箭头 hud_sou1..28（与卡片页/信息页同源，高德 ICON 恒等映射）
 *   车道      land_N（mm_land_N，40×55 原图，昼夜反着取）+ 1dp 分隔线
 *   大数字车速 80px（空闲/巡航）
 * 红绿灯    theme_tl_r / theme_tl_g（50×50 原图）
 * 电子眼    theme_widget_nav_camera_speed 限速圆牌 + 车速/剩余距离
 * cj 信息条 theme_minim_item_nav_bottom_bg 胶囊 + nav_jy 路况 + nav_exit 退出
 * 快捷行    nav_amap / nav_jia / nav_gongsi（45×45 原图）
 * 路况条    6dp 色段（语义对齐参考桌面）
 * </pre>
 *
 * 展开时按原型 1.22 倍整体放大（数值近似，非变换）。判据与 {@link NavCard#update} 一致。
 */
public class MinimNavCard extends RoundedCard {

    public interface Listener {
        void onOpenNav();
        void onGoHome();
        void onGoCompany();
        /** 导航卡右侧的 X：向高德发 10010，真正结束导航（不是拉起高德）。 */
        void onExitNav();
        /** 极简页左上角的 NiSA：切昼夜（顶栏隐藏后保留这个入口）。 */
        void onBrandClick();
    }

    private static final int MAX_LANES = 8;

    private final MinimCarView car;
    private final LinearLayout topCard;
    private final LinearLayout nvMain;
    private final ImageView arrow;
    private final LinearLayout textsCol;
    private final TextView dist;
    private final TextView roadName;
    private final LinearLayout spdWrap;
    private final TextView speed;
    private final TextView speedUnit;
    private final LinearLayout laneRow;
    /** v1.9.30：推荐车道提示（“请走第 N 车道”）。 */
    private final TextView laneTip;
    private final LinearLayout hldRow;
    private final ImageView hldLamp;
    private final TextView hldSec;
    private final TextView hldTxt;
    private final LinearLayout camPanel;
    private final TextView camLimit;
    private final TextView camSpeedVal;
    private final TextView camDistVal;
    private final LinearLayout cjBar;
    private final ImageView cjJy;
    private final TextView cjRemain;
    private final TextView cjEst;
    private final LinearLayout quickRow;
    private final LinearLayout tmcBar;

    private Listener listener;
    private boolean expanded;
    private float sc = 1f;   // 展开缩放（对齐原型 .cbody scale 1.22）

    /* v1.9.29：增量更新缓存——导航中每秒多次刷新，不能每次都重建车道/路况 View。 */
    private int lastLaneCount = -1;
    private int[] lastLaneIcons = new int[0];
    private boolean[] lastLaneAdv = new boolean[0];
    private int lastTmcHash = Integer.MIN_VALUE;
    private int lastArrowRes = Integer.MIN_VALUE;
    private int lastHldStatus = -99;

    public MinimNavCard(Context c) {
        super(c);
        /* 卡底:垂直渐变(与原位图采样色一致,昼 210,221,239→244,246,248 / 夜 42,60,89→40,50,69) */
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        MinimSkin.night()
                                ? new int[]{0xFF2A3C59, 0xFF283245}
                                : new int[]{0xFFD2DDEF, 0xFFF4F6F8});
        bg.setCornerRadius(0f);
        setBackground(bg);

        /* ---- 车模（v2.9.0：路面移除；车模住竖向布局流的弹性空档，见 MinimCarView。
         * 放在 col 末尾 spacer 的位置——顶部卡/红绿灯/电子眼/车道行占多少它就让多少，
         * 车底贴向 cj 条/快捷行一侧，结构上永远压不到其它内容。 ---- */

        LinearLayout col = Ui.col(c);
        addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        car = new MinimCarView(c);

        /* ---- 顶部卡（参考桌面 theme_minim_item_nav_top_bg，圆角 18） ---- */
        topCard = Ui.col(c);
        topCard.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                MinimSkin.night()
                        ? new int[]{0x26203045, 0x26203045}
                        : new int[]{0xCCD8DFE6, 0xCCD8DFE6}));
        java.lang.reflect.Method m2 = null;
        try {
            android.graphics.drawable.GradientDrawable gd = (android.graphics.drawable.GradientDrawable) topCard.getBackground();
            gd.setCornerRadius(s(18));
        } catch (Throwable ignored) {
        }

        nvMain = Ui.row(c);
        nvMain.setGravity(Gravity.CENTER_VERTICAL);

        arrow = new ImageView(c);
        arrow.setScaleType(ImageView.ScaleType.FIT_CENTER);
        arrow.setVisibility(GONE);
        nvMain.addView(arrow, Ui.lp(96, 96));

        textsCol = Ui.col(c);
        textsCol.setVisibility(GONE);
        dist = Ui.text(c, "", 34, MinimSkin.tx(), true);
        dist.setSingleLine(true);
        dist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        roadName = Ui.text(c, "", 15, MinimSkin.tx2(), false);
        roadName.setSingleLine(true);
        roadName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textsCol.addView(dist);
        textsCol.addView(roadName, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 4, 0, 0));
        nvMain.addView(textsCol, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 14, 0, 0, 0));

        spdWrap = Ui.row(c);
        spdWrap.setGravity(Gravity.CENTER);
        speed = Ui.text(c, "0", 80, MinimSkin.tx(), true);
        speed.setSingleLine(true);
        spdWrap.addView(speed);
        speedUnit = Ui.text(c, "km/h", 16, MinimSkin.tx2(), false);
        spdWrap.addView(speedUnit, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 6, 0, 0, 0));
        nvMain.addView(spdWrap, Ui.lp(0, LayoutParams.WRAP_CONTENT, 1f));

        topCard.addView(nvMain, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        /* ---- 车道行（v1.9.30：推荐车道蓝色高亮 + 下方“请走第 N 车道”） ---- */
        laneRow = Ui.row(c);
        laneRow.setGravity(Gravity.CENTER);
        laneRow.setVisibility(GONE);
        topCard.addView(laneRow, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        laneTip = Ui.text(c, "", 16, MinimSkin.acc(), true);
        laneTip.setGravity(Gravity.CENTER);
        laneTip.setSingleLine(true);
        laneTip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        laneTip.setVisibility(GONE);
        topCard.addView(laneTip, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 4, 0, 0));
        col.addView(topCard, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 24, 50, 24, 0));

        /* ---- 红绿灯（theme_tl_r / theme_tl_g 原图） ---- */
        hldRow = Ui.row(c);
        hldRow.setGravity(Gravity.CENTER);
        hldRow.setVisibility(GONE);
        hldRow.setPadding(16, 6, 18, 6);
        hldRow.setBackground(Ui.glass(12f, MinimSkin.panelFill(), MinimSkin.panelBrd()));
        hldLamp = new ImageView(c);
        hldLamp.setScaleType(ImageView.ScaleType.FIT_CENTER);
        hldRow.addView(hldLamp, Ui.lpm(40, 40, 0, 0, 0, 0, 0));
        hldSec = Ui.text(c, "", 34, MinimSkin.tx(), true);
        hldRow.addView(hldSec, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 10, 0, 0, 0));
        hldTxt = Ui.text(c, "", 14, MinimSkin.tx2(), false);
        hldRow.addView(hldTxt, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 8, 1, 0, 0));
        col.addView(hldRow, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 24, 14, 24, 0));

        /* ---- 电子眼面板（v1.9.25：横向大号，当前车速/剩余距离一眼可读） ---- */
        camPanel = Ui.row(c);
        camPanel.setGravity(Gravity.CENTER_VERTICAL);
        camPanel.setPadding(12, 8, 16, 8);
        camPanel.setBackground(Ui.glass(16f, MinimSkin.panelFill(), MinimSkin.panelBrd()));
        camPanel.setVisibility(GONE);
        camLimit = Ui.text(c, "60", 24, 0xFF222222, true);
        camLimit.setGravity(Gravity.CENTER);
        camLimit.setBackgroundResource(R.drawable.mm_speed_sign);
        camPanel.addView(camLimit, Ui.lp(64, 64));

        LinearLayout camSpeedCol = Ui.col(c);
        camSpeedCol.setGravity(Gravity.CENTER_HORIZONTAL);
        camSpeedCol.addView(Ui.text(c, "当前车速", 12, MinimSkin.tx3(), false));
        LinearLayout camSpeedRow = Ui.row(c);
        camSpeedRow.setGravity(Gravity.CENTER_VERTICAL);
        camSpeedVal = Ui.text(c, "--", 28, MinimSkin.tx(), true);
        camSpeedRow.addView(camSpeedVal);
        camSpeedRow.addView(Ui.text(c, "km/h", 11, MinimSkin.tx3(), false),
                Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 4, 0, 0, 0));
        camSpeedCol.addView(camSpeedRow);
        camPanel.addView(camSpeedCol, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, 0));

        LinearLayout camDistCol = Ui.col(c);
        camDistCol.setGravity(Gravity.CENTER_HORIZONTAL);
        camDistCol.addView(Ui.text(c, "剩余距离", 12, MinimSkin.tx3(), false));
        LinearLayout camDistRow = Ui.row(c);
        camDistRow.setGravity(Gravity.CENTER_VERTICAL);
        camDistVal = Ui.text(c, "--", 28, MinimSkin.tx(), true);
        camDistRow.addView(camDistVal);
        camDistRow.addView(Ui.text(c, "m", 11, MinimSkin.tx3(), false),
                Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 4, 0, 0, 0));
        camDistCol.addView(camDistRow);
        camPanel.addView(camDistCol, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 20, 0, 0, 0));

        /* v2.1.0：相机面板以前是 FrameLayout 绝对定位 top=275，v1.9.30 加了车道行后
         * 顶部卡变高，红绿灯行被往下推到 275 附近，相机面板正好盖住红绿灯倒计时
         * （2026-10-20 实车照片）。改成放进竖向 col，排在红绿灯行后面，彻底避免重叠。 */
        col.addView(camPanel, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 24, 10, 0, 0));

        /* 车模住弹性空档（weight=1）：信息面板多占一分它就矮一分，空闲时吃满。 */
        col.addView(car, Ui.lp(LayoutParams.MATCH_PARENT, 0, 1f));

        /* ---- cj 信息条（导航中；与快捷行互斥，t() 实证） ---- */
        cjBar = Ui.row(c);
        cjBar.setGravity(Gravity.CENTER_VERTICAL);
        cjBar.setVisibility(GONE);
        cjBar.setBackground(new android.graphics.drawable.GradientDrawable());
        {
            android.graphics.drawable.GradientDrawable gd = (android.graphics.drawable.GradientDrawable) cjBar.getBackground();
            gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            gd.setColor(MinimSkin.night() ? 0x33203045 : 0xFFE2E8F0);
            gd.setCornerRadius(s(50));
        }
        cjJy = new ImageView(c);
        cjJy.setImageBitmap(io.github.ybshayu.ns.ui.Vec.stroked(
                    io.github.ybshayu.ns.ui.IconPaths.PREV, 40,
                    0xFF323232));
        cjJy.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cjBar.addView(cjJy, Ui.lpm(22, 22, 0, 0, 0, 0, 0));
        cjRemain = Ui.text(c, "", 17, MinimSkin.tx(), true);
        cjBar.addView(cjRemain, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 10, 0, 0, 0));
        cjBar.addView(Ui.spacer(c));
        cjEst = Ui.text(c, "", 17, MinimSkin.tx(), true);
        cjBar.addView(cjEst);
        ImageView exitIco = new ImageView(c);
        exitIco.setImageBitmap(io.github.ybshayu.ns.ui.Vec.minim(
                    io.github.ybshayu.ns.ui.IconPaths.CLOSE, 40,
                    0xFF3A4A63, 0xFFD7DFEA));
        exitIco.setScaleType(ImageView.ScaleType.FIT_CENTER);
        exitIco.setPadding(s(8), s(8), s(8), s(8));
        exitIco.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onExitNav();   // 发 10010 结束高德导航
            }
        });
        cjBar.addView(exitIco, Ui.lpm(34, 34, 0, 12, 0, 0, 0));
        col.addView(cjBar, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 24, 14, 24, 0));

        /* ---- 快捷行（参考桌面 nav_amap / nav_jia / nav_gongsi） ---- */
        quickRow = Ui.row(c);
        quickRow.addView(quickBtn(c, io.github.ybshayu.ns.ui.IconPaths.NAVI, "高德", 0), Ui.lp(0, 52, 1f));
        quickRow.addView(quickBtn(c, io.github.ybshayu.ns.ui.IconPaths.HOUSE, "回家", 1), Ui.lpm(0, 52, 1f, 12, 0, 0, 0));
        quickRow.addView(quickBtn(c, io.github.ybshayu.ns.ui.IconPaths.OFFICE, "公司", 2), Ui.lpm(0, 52, 1f, 12, 0, 0, 0));
        col.addView(quickRow, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 20, 14, 20, 22));

        /* ---- 路况条（6dp 色段，贴底） ---- */
        tmcBar = Ui.row(c);
        tmcBar.setVisibility(GONE);
        tmcBar.setBackground(Ui.glass(3f, MinimSkin.chipFill(false), 0));
        col.addView(tmcBar, Ui.lpm(LayoutParams.MATCH_PARENT, 6, 0, 35, 8, 35, 10));

        /* v1.9.21：极简页隐藏顶栏后，NiSA 昼夜切换入口跟着没了。
         * 这里在导航卡左上角补一个轻量品牌字，点击仍然切昼夜，不恢复整条顶栏。 */
        TextView brand = Ui.text(c, "NiSA", 14, MinimSkin.tx2(), true);
        /* v2.7.2（P1-8）：原来是 0.7 透明度，浅纸底上几乎看不见；改成不透明。 */
        brand.setAlpha(1f);
        brand.setPadding(6, 2, 6, 2);
        brand.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onBrandClick();
            }
        });
        addView(brand, Ui.flpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START, 22, 0, 0, 0));

        applySizes();
    }

    private View quickBtn(Context c, String path, String label, final int which) {
        LinearLayout b = Ui.row(c);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.glass(14f, MinimSkin.panelFill(), MinimSkin.panelBrd()));
        ImageView ico = new ImageView(c);
        ico.setImageBitmap(io.github.ybshayu.ns.ui.Vec.minim(path, 22,
                0xFF3A4A63, 0xFFD7DFEA));
        ico.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.addView(ico, Ui.lp(22, 22));
        TextView t = Ui.text(c, label, 13, MinimSkin.tx(), false);
        b.addView(t, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 7, 0, 0, 0));
        b.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener == null) return;
                if (which == 0) listener.onOpenNav();
                else if (which == 1) listener.onGoHome();
                else listener.onGoCompany();
            }
        });
        return b;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    private int s(float base) {
        return (int) (base * sc + 0.5f);
    }

    /** 展开时整体放大 1.22（对齐原型 .cbody scale；数值近似）。 */
    public void setExpanded(boolean exp) {
        if (expanded == exp) return;
        expanded = exp;
        sc = exp ? 1.22f : 1f;
        applySizes();
        requestLayout();
    }

    private void applySizes() {
        /* v1.9.20：极简页铺满整屏后卡片变高，整体放大并减少顶部留白 */
        arrow.setLayoutParams(Ui.lp(s(108), s(108)));
        nvMain.setMinimumHeight(s(140));
        speed.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(96));
        speedUnit.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(18));
        dist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(40));
        roadName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(17));
        hldSec.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(34));
        uiSize(hldLamp, s(40), s(40));
        hldTxt.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(14));
        laneTip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(16));
        cjRemain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(19));
        cjEst.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(19));
        uiSize(cjJy, s(24), s(24));
        camLimit.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(24));
        uiSize(camLimit, s(64), s(64));
        camSpeedVal.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(28));
        camDistVal.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(28));
        /* 顶部卡从 50 上移到 20：去掉原来顶栏 66 + 卡内 50 的双重留白 */
        Ui.margin(topCard, s(24), s(20), s(24), 0);
        Ui.margin(cjBar, s(24), s(14), s(24), 0);
        Ui.margin(quickRow, s(20), s(14), s(20), s(22));
        Ui.margin(tmcBar, s(35), s(8), s(35), s(10));
        Ui.margin(camPanel, s(24), s(10), 0, 0);
        for (int i = 0; i < quickRow.getChildCount(); i++) {
            View b = quickRow.getChildAt(i);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) b.getLayoutParams();
            if (lp != null) {
                lp.height = s(52);
                b.setLayoutParams(lp);
            }
        }
        /* 车道图标/分隔线尺寸也随展开缩放（行内容每次 update 重建，这里只兜底） */
        if (laneRow.getChildCount() > 0) updateLaneSizes();
    }

    private void updateLaneSizes() {
        for (int i = 0; i < laneRow.getChildCount(); i++) {
            View v = laneRow.getChildAt(i);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
            if (lp == null) continue;
            boolean sep = !(v instanceof ImageView);
            lp.width = sep ? Math.max(1, s(1)) : s(24);
            lp.height = sep ? s(20) : s(34);
            v.setLayoutParams(lp);
        }
    }

    private static void uiSize(View v, int w, int h) {
        android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null) {
            lp.width = w;
            lp.height = h;
            v.setLayoutParams(lp);
        }
    }

    /** 每秒由 HomeScreen.updateNav 驱动。 */
    public void update(DataHub hub) {
        DataHub.Guide g = hub.guide;
        /* v2.1.6：导航/巡航状态改由 DataHub 统一判定（原先与卡片页各写一份）。 */
        boolean nav = hub.navigating();
        boolean cruise = hub.cruising();
        int sp = hub.car.speed >= 0 ? hub.car.speed : (g.fresh() ? g.curSpeed : -1);

        if (nav) {
            arrow.setVisibility(VISIBLE);
            textsCol.setVisibility(VISIBLE);
            spdWrap.setVisibility(GONE);
            int icon = g.newIcon >= 0 ? g.newIcon : g.icon;
            /* 环岛：ICON 11/12/17/18 且有 ROUNG_ABOUT_NUM 时用参考桌面带出口数字的图标 */
            int rb = io.github.ybshayu.ns.ui.IconAssets.roundabout(icon, g.roundaboutNum);
            if (rb != 0) {
                /* 环岛出口:RoundaboutPainter 绘制(三页同源) */
                int sz = arrow.getWidth() > 0 ? arrow.getWidth() : s(200);
                arrow.setImageBitmap(io.github.ybshayu.ns.ui.RoundaboutPainter.bitmap(
                        g.roundaboutNum, sz, MinimSkin.tx()));
                lastArrowRes = -1;
            } else {
                int res = MinimAssets.turn(icon);
                if (res != lastArrowRes) {
                    lastArrowRes = res;
                    arrow.setImageResource(res);
                }
            }
            Ui.setText(dist, NavCard.fmtDist(g.segRemainDis) + " 后");
            String rbTxt = io.github.ybshayu.ns.ui.IconPaths.roundaboutText(icon, g.roundaboutNum);
            StringBuilder sb = new StringBuilder();
            if (rbTxt.length() > 0) sb.append(rbTxt).append(" · ");
            if (g.nextRoad != null && g.nextRoad.length() > 0) sb.append(g.nextRoad);
            if (sb.length() == 0) sb.append(io.github.ybshayu.ns.ui.IconPaths.turnText(icon));
            Ui.setText(roadName, sb.toString());
        } else if (cruise) {
            /* v1.9.29：巡航态与卡片页/信息页对齐——
             * 通用直行箭头 + 大字巡航路名 + 小字「巡航中 · 车速」。 */
            arrow.setVisibility(VISIBLE);
            textsCol.setVisibility(VISIBLE);
            spdWrap.setVisibility(GONE);
            int res = MinimAssets.turn(9);
            if (res != lastArrowRes) {
                lastArrowRes = res;
                arrow.setImageResource(res);
            }
            String road = g.cruiseRoad != null && g.cruiseRoad.length() > 0 ? g.cruiseRoad : "";
            Ui.setText(dist, road.length() > 0 ? road : "巡航中");
            Ui.setText(roadName, sp >= 0 ? "巡航中 · " + sp + " km/h" : "巡航中");
        } else {
            arrow.setVisibility(GONE);
            textsCol.setVisibility(GONE);
            spdWrap.setVisibility(VISIBLE);
            Ui.setText(speed, sp >= 0 ? String.valueOf(sp) : "0");
        }

        updateLanes(hub);
        updateHld(hub);
        updateCam(hub);
        updateTmc(hub, nav);

        /* ch ⇄ cj 互斥（t() 实证）：导航中快捷行整排换成信息条 */
        cjBar.setVisibility(nav ? VISIBLE : GONE);
        quickRow.setVisibility(nav ? GONE : VISIBLE);
        if (nav) {
            Ui.setText(cjRemain, "剩余 " + NavCard.fmtDist(g.routeRemainDis));
            int min = g.routeRemainTime > 0 ? Math.max(1, g.routeRemainTime / 60) : -1;
            Ui.setText(cjEst, min > 0 ? "预计 " + min + " 分钟" : "");
        }
    }

    /**
     * 车道行（v1.9.30）。
     *
     * <p>用户反馈“没有告诉我具体走哪个车道、推荐图标不好看”。这里按卡片页的语义补上：
     * 推荐车道用蓝色玻璃底 + 蓝色箭头 + 下方“请走第 N 车道”；图标放大到 36×50，
     * 超过 5 条时自动缩到 28×40，避免挤出卡片。
     */
    private void updateLanes(DataHub hub) {
        DataHub.Lane[] lanes = hub.lanes;
        /* v1.9.29：巡航也允许显示，生命周期由 laneLive 统一判断。
         * v2.1.6：外层门控收到 DataHub.laneVisible()，三主页同一份。 */
        boolean live = hub.laneVisible();
        int n = live ? Math.min(lanes.length, MAX_LANES) : 0;
        if (n == 0) {
            laneRow.setVisibility(GONE);
            laneTip.setVisibility(GONE);
            if (lastLaneCount != -1) {
                laneRow.removeAllViews();
                lastLaneCount = -1;
            }
            return;
        }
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
            Context c = getContext();
            int baseW = n > 5 ? s(28) : s(36);
            int baseH = n > 5 ? s(40) : s(50);
            int gap = n > 5 ? s(4) : s(8);
            StringBuilder advised = new StringBuilder();
            /* v2.1.6：推荐车道底色改跟「推荐车道箭头」用户配色走（原先写死强调蓝，
             * 设置页那个槽位对极简模式不生效）；箭头按底色亮度自动反色，
             * 免得用户调成浅色后白底白箭头。默认仍是蓝底白箭头，观感不变。 */
            int advBg = Palette.laneAdvColor();
            int advFg = Palette.onColor(advBg);
            /* v2.1.9：所有车道统一尺寸的圆角框。原来只有推荐车道有框、还比别的大 8dp，
             * 高德不标推荐时整排变成光秃秃的原图箭头——同一块区域两种长相，
             * 实车反馈「很奇怪也很难看」。现在推荐车道实底高亮，其余中性描边框。 */
            int cellW = baseW + s(8);
            int cellH = baseH + s(8);
            int plainBg = Palette.alpha(MinimSkin.tx(), 0x10);
            int plainLine = Palette.alpha(MinimSkin.tx(), 0x24);
            /* 箭头不能用 Palette.laneColor()：它默认是近白色（TX=0xFFF2F5F9），
             * 极简卡白天是浅底，白色箭头等于看不见。用极简自己的正文色，
             * 再压到 70% 让它比推荐车道弱一档。 */
            int plainFg = Palette.alpha(MinimSkin.tx(), 0xB4);
            for (int i = 0; i < n; i++) {
                /* v2.1.0：只信 trafficLaneAdvised。旧兜底会把 b30/b15/b34 误判成推荐，
                 * 没有推荐标记时仍写“请走第 1 车道”（2026-10-20 实车日志 17:22:48）。
                 * 高德推荐几条就高亮几条、文字也写几条。 */
                boolean adv = lanes[i].advised;
                lastLaneIcons[i] = lanes[i].backIcon;
                lastLaneAdv[i] = lanes[i].advised;
                if (adv) {
                    if (advised.length() > 0) advised.append("、");
                    advised.append(i + 1);
                }

                FrameLayout cell = Ui.frame(c);
                /* v2.1.9：每一条车道都有框，尺寸一致——推荐车道用实底高亮，
                 * 其余用中性描边。车道数量完全跟高德的 drive_way_size 走。 */
                cell.setBackground(adv
                        ? Ui.glass(10f, advBg, 0)
                        : Ui.glass(10f, plainBg, plainLine));
                LanePainterView iv = new io.github.ybshayu.ns.ui.LanePainterView(c);
                /* 推荐车道箭头与实底反色；普通车道用车道色（默认正文色）。 */
                iv.setLane(lanes[i].backIcon, adv ? advFg : plainFg);
                cell.addView(iv, Ui.flGravity(baseW, baseH, Gravity.CENTER));
                laneRow.addView(cell, Ui.lpm(cellW, cellH, 0, gap, 0, gap, 0));
            }
            if (advised.length() > 0) {
                Ui.setText(laneTip, "请走第 " + advised + " 车道");
                laneTip.setVisibility(VISIBLE);
            } else {
                laneTip.setVisibility(GONE);
            }
        }
        laneRow.setVisibility(VISIBLE);
    }

    private void updateHld(DataHub hub) {
        DataHub.TrafficLight tl = hub.tl;
        /* v2.1.6：判据收到 DataHub.tlVisible()——原先这里多一个 !driving，
         * 造成「卡片页还亮着、极简页已经没了」。红绿灯本身 10 秒就过期。 */
        if (!hub.tlVisible()) {
            hldRow.setVisibility(GONE);
            return;
        }
        boolean red = tl.status == 1;
        hldRow.setVisibility(VISIBLE);
        Ui.setText(hldSec, String.valueOf(Math.max(0, tl.leftNow())));
        Ui.setText(hldTxt, "秒 · " + (red ? "红灯" : "绿灯"));
        if (lastHldStatus != tl.status) {
            lastHldStatus = tl.status;
            hldLamp.setImageBitmap(io.github.ybshayu.ns.ui.Vec.bitmap(
                    red ? "M25 25m-20 0a20 20 0 1 0 40 0a20 20 0 1 0 -40 0"
                        : "M25 25m-20 0a20 20 0 1 0 40 0a20 20 0 1 0 -40 0",
                    40, red ? 0xFFE34D4D : 0xFF55CE70, 0f, true));
        }
    }

    private void updateCam(DataHub hub) {
        DataHub.Guide g = hub.guide;
        /* v2.1.6：门控收到 DataHub.cameraVisible()（行驶中 + 帧新鲜）。 */
        if (!hub.cameraVisible()) {
            camPanel.setVisibility(GONE);
            return;
        }
        camPanel.setVisibility(VISIBLE);
        if (g.cameraSpeed > 0) {
            camLimit.setVisibility(VISIBLE);
            Ui.setText(camLimit, String.valueOf(g.cameraSpeed));
        } else {
            camLimit.setVisibility(GONE);
        }
        Ui.setText(camSpeedVal, g.curSpeed >= 0 ? String.valueOf(g.curSpeed) : "--");
        Ui.setText(camDistVal, g.cameraDist >= 0 ? String.valueOf(g.cameraDist) : "--");
    }

    private void updateTmc(DataHub hub, boolean nav) {
        DataHub.Tmc t = hub.tmc;
        if (!nav || !t.fresh() || !t.enabled || t.segs == null || t.segs.length == 0) {
            if (tmcBar.getVisibility() != GONE) {
                tmcBar.setVisibility(GONE);
                tmcBar.removeAllViews();
            }
            lastTmcHash = Integer.MIN_VALUE;
            return;
        }
        int h = 17;
        for (DataHub.TmcSeg seg : t.segs) {
            h = h * 31 + seg.status * 7 + seg.percent * 13 + seg.number;
        }
        if (h == lastTmcHash) {
            tmcBar.setVisibility(VISIBLE);
            return;
        }
        lastTmcHash = h;
        tmcBar.setVisibility(VISIBLE);
        tmcBar.removeAllViews();
        for (int i = 0; i < t.segs.length; i++) {
            DataHub.TmcSeg seg = t.segs[i];
            View v = new View(getContext());
            // v1.9.11：高德语义 0未知/1畅通/2缓行/3拥堵/4严重（依据见 TmcBarView 注释）
            // v1.9.15：s10 哨兵段（实车每帧都有）落灰，不能按 ">=4" 画成深红
            v.setBackgroundColor(seg.status == 1 ? Palette.GRN : seg.status == 2 ? Palette.AMB
                    : seg.status == 3 ? Palette.RED : seg.status == 4 ? 0xFF8B1A1A : 0xFF9AA4B2);
            tmcBar.addView(v, Ui.lp(0, 6, Math.max(1f, seg.percent)));
        }
    }
}
