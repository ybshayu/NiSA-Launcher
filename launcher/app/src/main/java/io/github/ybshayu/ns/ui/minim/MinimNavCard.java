package io.github.ybshayu.ns.ui.minim;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.data.Heading;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;
import io.github.ybshayu.ns.ui.home.NavCard;

/**
 * 极简模式·导航卡。
 *
 * <p><b>v1.0.6（用户 2026-12-21 给图要求）：导航模块整段换成卡片页 {@code NavInfoCard}
 * 的那一套结构</b>，但保留极简页自己的浅色卡面（不搬深色玻璃）：
 * <pre>
 *   三球行   车速圆牌（没超速蓝环 / 超速红环） + 红绿灯读秒 + 限速圆牌
 *   车道条   连体蓝底长条 + 白箭头，推荐车道格加一层半透明白底 + 「请走第 N 车道」
 *   路名行   当前路名 + 「↑ 车头 北」
 *   蓝块     转向箭头 + 距离 + 下一段路名
 *   电子眼   「电子眼 210 m」小胶囊（替掉原来的大面板）
 * </pre>
 *
 * <p>与卡片页导航卡刻意不同的是：<b>剩余里程 / 预计时间 / 到达时刻没有搬进来</b>——
 * 极简页底部本来就有那条「剩余 x 公里 · 预计 x 分钟」的 cj 条，再放一遍就是重复；
 * 底部的路况条同理继续留在卡外。
 *
 * <p>车模按用户选择缩到 0.72 倍（模块多了，原尺寸会把车挤出卡片）。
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

    /* 蓝色动作块 / 车道条共用一组蓝（与卡片页一致） */
    private static final int BLK_TOP = 0xFF2B7CF2, BLK_BOT = 0xFF1660DD;
    private static final int C_BLUE = 0xFF1F6FEB;
    private static final int C_RED = 0xFFE03A2C;
    private static final int C_SPEED_BG = 0xF7FFFFFF;
    /** 路名 / 电子眼这行统一白字（用户 2026-12-21 要求）。 */
    private static final int C_TEXT_WHITE = 0xFFFFFFFF;
    /** 「请走第 N 车道」提示：绿色（用户 2026-12-21 要求）。 */
    private static final int C_LANE_TIP_GREEN = 0xFF22C55E;

    /* 空闲态的大数字车速块已按用户要求删除（2026-12-21）。 */

    /* ---- 三球行 ---- */
    private final LinearLayout balls;
    private final FrameLayout spdBall;
    private final TextView spdNum;
    private final TextView spdUnit;
    /** 红绿灯读秒：直接复用卡片页那套自绘胶囊（实心红/绿渐变 + 白灯点 + 白数字）。 */
    private final io.github.ybshayu.ns.ui.home.LampSlotView lampSlot;
    private final TextView limBall;

    /* ---- 车道条 / 路名行 / 蓝块 / 电子眼 ---- */
    private final LinearLayout laneRow;
    private final TextView laneTip;
    private final LinearLayout roadRow;
    private final TextView roadName;
    private final TextView dirTxt;
    private final LinearLayout blueBlock;
    private final ImageView arrow;
    private final TextView blueNum;
    private final TextView blueUnit;
    private final TextView blueRoad;
    private final LinearLayout camPill;
    private final TextView camTxt;
    private final io.github.ybshayu.ns.ui.IconView camIcon;

    /* ---- 剩余里程 / 预计时间 / 到达时刻（与卡片页 NavInfoCard 那行完全一致） ---- */
    private final LinearLayout remainRow;
    private final TextView rKm;
    private final TextView rMin;
    private final TextView rArr;
    /* ---- 车模 / 底部 ---- */
    private final LinearLayout quickRow;
    private final LinearLayout tmcBar;

    private Listener listener;
    private boolean expanded;
    private float sc = 1f;   // 展开缩放（对齐原型 .cbody scale 1.22）

    /* 增量更新缓存——导航中每秒多次刷新，不能每次都重建车道/路况 View。 */
    private int lastLaneCount = -1;
    private int[] lastLaneIcons = new int[0];
    private boolean[] lastLaneAdv = new boolean[0];
    private int lastTmcHash = Integer.MIN_VALUE;
    private int lastArrowRes = Integer.MIN_VALUE;
    private int lastHldStatus = -99;

    /* 车速圆牌的底留在字段里：超速要让它白↔浅红呼吸、描边跟着变粗（卡片页同款）。 */
    private android.graphics.drawable.GradientDrawable spdBallBg;
    private android.animation.ValueAnimator pulseAnim;
    private boolean speedingState;

    public MinimNavCard(Context c) {
        super(c);
        /* 卡底:垂直渐变(与原位图采样色一致,昼 210,221,239→244,246,248 / 夜 42,60,89→40,50,69)
         * 下面这对颜色只是"没自定义时"的兜底，实际卡底跟设置页「卡片底色」走。 */
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0xFFD2DDEF, 0xFFF4F6F8});
        bg.setCornerRadius(0f);
        setBackground(bg);
        /* 卡底颜色 + 不透明度：统一由 MinimSkin.applyCardBg 重打。 */
        applyCardBg();

        LinearLayout col = Ui.col(c);
        addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        /* 空闲态的大数字车速块已删除（用户 2026-12-21），空闲时这个位置留空。 */

        /* ================= 三球行：车速 / 红绿灯读秒 / 限速 ================= */
        balls = Ui.row(c);
        balls.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        balls.setVisibility(GONE);

        /* 车速圆牌（没超速白底蓝环、超速白底红环） */
        spdBall = Ui.frame(c);
        spdBallBg = speedBallBg(false);
        spdBall.setBackground(spdBallBg);
        LinearLayout spdCol = Ui.col(c);
        spdCol.setGravity(Gravity.CENTER);
        spdNum = Ui.text(c, "—", 40, C_BLUE, true);
        spdNum.setGravity(Gravity.CENTER);
        spdNum.setIncludeFontPadding(false);
        spdCol.addView(spdNum, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0f, 0, 5, 0, 0));
        spdUnit = Ui.text(c, "km/h", 13, C_BLUE, false);
        spdUnit.setGravity(Gravity.CENTER);
        spdUnit.setIncludeFontPadding(false);
        spdCol.addView(spdUnit, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0f, 0, 2, 0, 0));
        spdBall.addView(spdCol, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        balls.addView(spdBall, Ui.lp(s(88), s(88)));

        /* 红绿灯读秒：与卡片页同一套（LampSlotView 自绘的实心胶囊 + 白灯点 + 白数字）。 */
        lampSlot = new io.github.ybshayu.ns.ui.home.LampSlotView(c);
        lampSlot.setPillHeightRatio(0.86f);
        lampSlot.setVisibility(GONE);
        balls.addView(lampSlot, Ui.lpm(s(88), s(88), 0, s(6), 0, s(6), 0));

        /* 限速圆牌：白底 + 粗红环 + 黑字（国标限速牌） */
        limBall = Ui.text(c, "—", 40, 0xFF141414, true);
        limBall.setGravity(Gravity.CENTER);
        limBall.setIncludeFontPadding(false);
        android.graphics.drawable.GradientDrawable lbg = new android.graphics.drawable.GradientDrawable();
        lbg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        lbg.setColor(0xFFFFFFFF);
        lbg.setStroke(s(7), C_RED);
        limBall.setBackground(lbg);
        balls.addView(limBall, Ui.lpm(s(88), s(88), 0, s(4), 0, s(4), 0));
        col.addView(balls, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0, 14, 20, 14, 0));

        /* ================= 车道条：连体蓝底 + 白箭头 ================= */
        laneRow = Ui.row(c);
        laneRow.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable laneBg =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{BLK_TOP, BLK_BOT});
        laneBg.setCornerRadius(s(12));
        laneRow.setBackground(laneBg);
        laneRow.setVisibility(GONE);
        /* 蓝底跟着车道数走：WRAP_CONTENT，三车道就只包三格（用户 2026-12-21 要求联动缩放），
         * 且整条在卡片里水平居中（不贴左）。 */
        LinearLayout.LayoutParams laneLp = Ui.lpm(LayoutParams.WRAP_CONTENT, s(70),
                0, s(12), 12, s(10), 0);
        laneLp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(laneRow, laneLp);
        laneTip = Ui.text(c, "", 22, C_TEXT_WHITE, true);
        laneTip.setGravity(Gravity.CENTER);
        laneTip.setSingleLine(true);
        laneTip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        laneTip.setVisibility(GONE);
        col.addView(laneTip, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0, 24, 6, 24, 0));

        /* ================= 路名行：路名 + ↑ 车头 x ================= */
        roadRow = Ui.row(c);
        roadRow.setGravity(Gravity.CENTER_VERTICAL);
        roadRow.setVisibility(GONE);
        roadName = Ui.text(c, "—", 27, C_TEXT_WHITE, true);
        roadName.setSingleLine(true);
        roadName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        roadRow.addView(roadName, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));
        roadRow.addView(Ui.spacer(c), Ui.lpm(0, 1, 1f, 0, 0, 0, 0));
        dirTxt = Ui.text(c, "", 15, C_TEXT_WHITE, false);
        roadRow.addView(dirTxt, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, s(6), 0, 0, 0));
        col.addView(roadRow, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0, 14, 4, 24, 0));

        /* ================= 蓝色动作块：箭头 + 距离 + 下一段路名 ================= */
        blueBlock = Ui.row(c);
        blueBlock.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bbg =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{BLK_TOP, BLK_BOT});
        bbg.setCornerRadius(s(6));
        blueBlock.setBackground(bbg);
        blueBlock.setPadding(s(14), 0, s(14), 0);
        blueBlock.setVisibility(GONE);

        arrow = new ImageView(c);
        arrow.setScaleType(ImageView.ScaleType.FIT_CENTER);
        blueBlock.addView(arrow, Ui.lpm(s(52), s(52), 0, 0, 0, s(10), 0));

        LinearLayout bcol = Ui.col(c);
        bcol.setGravity(Gravity.CENTER);
        LinearLayout numRow = Ui.row(c);
        numRow.setBaselineAligned(true);
        blueNum = Ui.text(c, "", 42, 0xFFFFFFFF, true);
        numRow.addView(blueNum);
        blueUnit = Ui.text(c, "", 20, 0xF2FFFFFF, true);
        numRow.addView(blueUnit, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, s(3), 0, 0, 0));
        bcol.addView(numRow, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));
        blueRoad = Ui.text(c, "", 18, 0xF2FFFFFF, false);
        blueRoad.setSingleLine(true);
        blueRoad.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bcol.addView(blueRoad, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, s(-3), 0, 0));
        blueBlock.addView(bcol, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));
        col.addView(blueBlock, Ui.lpm(LayoutParams.MATCH_PARENT, s(84),
                0, 14, 6, 24, 0));

        /* ---- 路况条：用户 2026-12-21 要求从卡片底部移到蓝块和剩余行之间，
         *      横向宽度跟蓝块对齐（左 0 / 右 6），高度仍是 6dp 色段。 ---- */
        tmcBar = Ui.row(c);
        tmcBar.setVisibility(GONE);
        tmcBar.setBackground(Ui.glass(3f, MinimSkin.chipFill(false), 0));
        col.addView(tmcBar, Ui.lpm(LayoutParams.MATCH_PARENT, 6, 0, 14, 4, 24, 4));

        /* ================= 电子眼胶囊 ================= */
        camPill = Ui.row(c);
        camPill.setGravity(Gravity.CENTER_VERTICAL);
        /* 用户 2026-12-21：电子眼胶囊照卡片页 NavInfoCard 来 —— 深色半透明底 + 白描边
         * （PILL_BG 0x4D000000 / PILL_BD 0x26FFFFFF），图标随 CAMERA_TYPE 换。 */
        camPill.setBackground(Ui.glass(17f, 0x4D000000, 0x26FFFFFF));
        camPill.setPadding(s(11), 0, s(14), 0);
        camPill.setVisibility(GONE);
        camIcon = Ui.icon(c, IconPaths.EYE_GENERIC, s(16), C_TEXT_WHITE);
        camPill.addView(camIcon, Ui.lpm(s(16), s(16), 0, 0, 0, s(6), 0));
        camTxt = Ui.text(c, "", 17, C_TEXT_WHITE, true);
        camPill.addView(camTxt);

        /* ================= 剩余里程 / 预计时间 / 到达时刻 =================
         * 用户 2026-12-21：把卡片页那一行「8.6km 29分钟 16:30 到达」原样搬过来。
         * 字号/配色/间距逐项对齐 NavInfoCard：
         * 22sp 白粗体 km + 22sp 绿 0xFF4ADE80 分钟 + 18sp 白 到达时刻，整行居中。
         * 顺序也跟卡片页一致：蓝块 → 剩余行 → 底行（电子眼）。 */
        remainRow = Ui.row(c);
        remainRow.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        remainRow.setVisibility(GONE);
        rKm = Ui.text(c, "", 22, C_TEXT_WHITE, true);
        rMin = Ui.text(c, "", 22, 0xFF4ADE80, true);
        rArr = Ui.text(c, "", 18, C_TEXT_WHITE, false);
        remainRow.addView(rKm);
        remainRow.addView(rMin, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, s(7), 0, 0, 0));
        remainRow.addView(rArr, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, s(7), 0, 0, 0));
        col.addView(remainRow, Ui.lpm(LayoutParams.MATCH_PARENT, s(24),
                0, 12, 2, 24, 0));

        /* 电子眼胶囊挪到剩余行下面（卡片页的底行位置）。 */
        col.addView(camPill, Ui.lpm(LayoutParams.WRAP_CONTENT, s(34),
                0, 6, 4, 24, 0));

        /* 车模已按用户要求删除（2026-12-21），这里改放一个弹性空档撑住布局。 */
        col.addView(Ui.spacer(c), Ui.lp(LayoutParams.MATCH_PARENT, 0, 1f));

        /* ---- cj 信息条：用户 2026-12-21 要求整条拿掉（剩余/预计已由上面那行负责）。
         * 退出导航的入口当时挂在这条里，一并移除。 ---- */

        /* ---- 快捷行（参考桌面 nav_amap / nav_jia / nav_gongsi） ---- */
        quickRow = Ui.row(c);
        quickRow.addView(quickBtn(c, IconPaths.NAVI, "高德", 0), Ui.lp(0, 52, 1f));
        quickRow.addView(quickBtn(c, IconPaths.HOUSE, "回家", 1),
                Ui.lpm(0, 52, 1f, 12, 0, 0, 0));
        quickRow.addView(quickBtn(c, IconPaths.OFFICE, "公司", 2),
                Ui.lpm(0, 52, 1f, 12, 0, 0, 0));
        col.addView(quickRow, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0, 20, 14, 20, 22));

        /* 路况条已上移到蓝块下方（见上）。 */

        /* 极简页隐藏顶栏后，NiSA 昼夜切换入口保留在导航卡左上角。 */
        TextView brand = Ui.text(c, "NiSA", 14, MinimSkin.tx2(), true);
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

    /** 车速圆牌的底：白底 + 圆环（超速换红环）。 */
    private android.graphics.drawable.GradientDrawable speedBallBg(boolean speeding) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setColor(C_SPEED_BG);
        d.setStroke(s(6), speeding ? C_RED : C_BLUE);
        return d;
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

    /** 卡底颜色 / 不透明度一起重打（设置页「卡片底色」「卡片不透明度」）。 */
    public void applyCardBg() {
        MinimSkin.applyCardBg(this, 0xFFD2DDEF, 0xFFF4F6F8, 0xFF2A3C59, 0xFF283245);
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
        arrow.setLayoutParams(Ui.lpm(s(52), s(52), 0, 0, 0, s(10), 0));

        /* 三球 */
        uiSize(spdBall, s(94), s(94));
        spdNum.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(40));
        spdUnit.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(12));
        spdBallBg.setStroke(s(6), speedingState ? C_RED : C_BLUE);
        uiSize(lampSlot, s(94), s(94));
        uiSize(limBall, s(88), s(88));
        limBall.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(40));
        android.graphics.drawable.Drawable lbg = limBall.getBackground();
        if (lbg instanceof android.graphics.drawable.GradientDrawable) {
            ((android.graphics.drawable.GradientDrawable) lbg.mutate()).setStroke(s(7), C_RED);
        }

        /* 车道 / 路名 / 蓝块 / 电子眼 */
        laneTip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(22));
        roadName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(27));
        dirTxt.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(15));
        blueNum.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(38));
        blueUnit.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(18));
        blueRoad.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(17));
        camTxt.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(17));
        rKm.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(22));
        rMin.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(22));
        rArr.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s(18));

        Ui.margin(quickRow, s(20), s(14), s(20), s(22));
        Ui.margin(tmcBar, s(14), s(4), s(24), s(4));
        for (int i = 0; i < quickRow.getChildCount(); i++) {
            View b = quickRow.getChildAt(i);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) b.getLayoutParams();
            if (lp != null) {
                lp.height = s(52);
                b.setLayoutParams(lp);
            }
        }
        /* 车道条尺寸随缩放变化 —— 直接把缓存清掉，下一次 update 按新比例重建。 */
        lastLaneCount = -1;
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
        boolean nav = hub.navigating();
        boolean cruise = hub.cruising();
        int sp = hub.car.speed >= 0 ? hub.car.speed : (g.fresh() ? g.curSpeed : -1);
        boolean active = nav || cruise;

        /* 空闲：大数字车速；导航/巡航：三球 + 路名 + 蓝块 */
        balls.setVisibility(active ? VISIBLE : GONE);
        roadRow.setVisibility(active ? VISIBLE : GONE);
        blueBlock.setVisibility(nav ? VISIBLE : GONE);

        if (!active) {
            setSpeedStyle(false);   // 回空闲态别让红环还在闪
        } else {
            /* 三球：车速（总线优先，回落高德） / 红绿灯 / 限速 */
            int lim = g.limitedSpeed;
            Ui.setText(spdNum, sp >= 0 ? String.valueOf(sp) : "0");
            Ui.setText(limBall, lim > 0 ? String.valueOf(lim) : "—");
            setSpeedStyle(lim > 0 && sp > lim);

            if (hub.tlVisible()) {
                lampSlot.setVisibility(VISIBLE);
                lampSlot.setLamp(hub.tl.status == 1, hub.tl.leftNow());
            } else {
                lampSlot.setVisibility(GONE);
            }

            /* 路名 + 车头方位 */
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

            if (nav) updateBlue(g);
        }

        updateLanes(hub, active);
        updateCam(hub);

        /* 剩余里程 / 分钟 / 到达：文案与卡片页保持一字不差。 */
        if (nav && g.routeRemainDis > 0) {
            boolean hasTime = g.routeRemainTime > 0;
            remainRow.setVisibility(VISIBLE);
            Ui.setText(rKm, fmtKm(g.routeRemainDis));
            Ui.setText(rMin, hasTime ? Math.max(1, g.routeRemainTime / 60) + "分钟" : "");
            Ui.setText(rArr, hasTime ? arriveAtClock(g.routeRemainTime) + " 到达" : "");
            rMin.setVisibility(hasTime ? VISIBLE : GONE);
            rArr.setVisibility(hasTime ? VISIBLE : GONE);
        } else {
            remainRow.setVisibility(GONE);
        }

        /* 导航中隐藏快捷行（cj 信息条已按用户要求整条拿掉）。 */
        /* 用户 2026-12-21：快捷入口（高德/回家/公司）导航中也常驻，不再随导航隐藏。 */
        quickRow.setVisibility(VISIBLE);
        updateTmc(hub, nav);
    }

    /**
     * 三球里的车速牌风格（与卡片页 NavInfoCard 同款逻辑）：没超速蓝环蓝字、静态不闪；
     * 超速红环红字，底色白↔浅红、描边 6→12 呼吸。只在状态切换时动，避免每秒重启动画。
     */
    private void setSpeedStyle(boolean speeding) {
        if (speeding == speedingState) return;
        speedingState = speeding;
        int color = speeding ? C_RED : C_BLUE;
        spdNum.setTextColor(color);
        spdUnit.setTextColor(color);
        if (speeding) {
            if (pulseAnim == null) {
                pulseAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
                pulseAnim.setDuration(560);
                pulseAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                pulseAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                pulseAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(android.animation.ValueAnimator a) {
                        float t = (Float) a.getAnimatedValue();
                        spdBallBg.setColor(Palette.mix(C_SPEED_BG, 0xFFFFD9D3, t));
                        spdBallBg.setStroke(s(6) + Math.round(s(6) * t), C_RED);
                    }
                });
            }
            pulseAnim.start();
        } else {
            if (pulseAnim != null) {
                pulseAnim.cancel();
                pulseAnim = null;
            }
            spdBallBg.setColor(C_SPEED_BG);
            spdBallBg.setStroke(s(6), C_BLUE);
        }
    }

    /** 蓝块：转向箭头 + 距离数字/单位 + 下一段路名。 */
    private void updateBlue(DataHub.Guide g) {
        int icon = g.newIcon >= 0 ? g.newIcon : g.icon;
        int rb = io.github.ybshayu.ns.ui.IconAssets.roundabout(icon, g.roundaboutNum);
        if (rb != 0) {
            int sz = arrow.getWidth() > 0 ? arrow.getWidth() : s(58);
            arrow.setImageBitmap(io.github.ybshayu.ns.ui.RoundaboutPainter.bitmap(
                    g.roundaboutNum, sz, 0xFFFFFFFF));
            lastArrowRes = -1;
        } else {
            int res = MinimAssets.turn(icon);
            if (res != lastArrowRes) {
                lastArrowRes = res;
                arrow.setImageResource(res);
            }
            arrow.setColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN);
        }

        String fmt = NavCard.fmtDist(g.segRemainDis);
        /* 从字符串开头扒出「数字部分」当大号数字，剩下的单位（公里/米）当小号单位。 */
        int i = 0;
        while (i < fmt.length() && (Character.isDigit(fmt.charAt(i)) || fmt.charAt(i) == '.')) i++;
        String num = fmt.substring(0, i);
        String unit = fmt.substring(i).trim();
        Ui.setText(blueNum, num);
        /* 「公里 / 米」换成 km / m：蓝块里要跟卡片页一样是短单位，不然数字被挤。 */
        Ui.setText(blueUnit, unit.replace("公里", "km").replace("米", "m"));

        String rbTxt = IconPaths.roundaboutText(icon, g.roundaboutNum);
        StringBuilder sb = new StringBuilder();
        if (rbTxt.length() > 0) sb.append(rbTxt).append(" · ");
        if (g.nextRoad != null && g.nextRoad.length() > 0) sb.append(g.nextRoad);
        if (sb.length() == 0) sb.append(IconPaths.turnText(icon));
        Ui.setText(blueRoad, sb.toString());
    }

    /**
     * 车道条（连体蓝底 + 白箭头，与卡片页同一套观感）。
     *
     * <p>推荐车道格叠一层半透明白底把箭头衬出来，其余格用 70% 白箭头；
     * 下方「请走第 N 车道」沿用极简页原有提示。
     */
    private void updateLanes(DataHub hub, boolean active) {
        DataHub.Lane[] lanes = hub.lanes;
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
            /* 与卡片页 NavInfoCard 完全一致：每格宽 ≤78，车道多了压缩；格高 54、图标 44；
             * 格间一条 1×36 的 0x3DFFFFFF 细竖线；推荐车道白箭头叠 3 层压到实心纯白，
             * 其余 0x8CFFFFFF 叠 2 层（单层会被蓝底压成灰蓝）。 */
            /* 可用宽是卡片内容的实际像素宽（≈490 − 左右 margin 48 = 442），**不跟着 sc 放大**——
             * 展开时卡宽没变，跟着放大就会把多车道顶出蓝底。车道少时封顶 s(78)（不撑大），
             * 车道多时压缩，保证蓝底永远正好包住格子。 */
            int avail = 440;
            int unit = Math.min(s(84), Math.max(s(30), (avail - (n - 1)) / n));
            StringBuilder advised = new StringBuilder();
            for (int i = 0; i < n; i++) {
                boolean adv = lanes[i].advised;
                lastLaneIcons[i] = lanes[i].backIcon;
                lastLaneAdv[i] = lanes[i].advised;
                if (adv) {
                    if (advised.length() > 0) advised.append("、");
                    advised.append(i + 1);
                }
                if (i > 0) {
                    View sep = new View(c);
                    sep.setBackgroundColor(0x3DFFFFFF);
                    laneRow.addView(sep, new LinearLayout.LayoutParams(s(1), s(46)));
                }
                FrameLayout cell = Ui.frame(c);
                ImageView iv = new ImageView(c);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                cell.addView(iv, new FrameLayout.LayoutParams(s(56), s(56), Gravity.CENTER));
                laneRow.addView(cell, new LinearLayout.LayoutParams(unit, s(68)));
                int laneRes = io.github.ybshayu.ns.ui.IconAssets.lane(lanes[i].backIcon);
                iv.setImageDrawable(adv
                        ? laneIcon(laneRes, 0xFFFFFFFF, 3)
                        : laneIcon(laneRes, 0x8CFFFFFF, 2));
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

    /** 车道箭头：同一张 land_N 叠 layers 层、统一染 color（与卡片页同一套做法）。 */
    private android.graphics.drawable.Drawable laneIcon(int res, int color, int layers) {
        android.graphics.drawable.Drawable[] ly =
                new android.graphics.drawable.Drawable[layers];
        for (int k = 0; k < layers; k++) {
            ly[k] = getResources().getDrawable(res);
            ly[k].setColorFilter(color, PorterDuff.Mode.SRC_IN);
        }
        return new android.graphics.drawable.LayerDrawable(ly);
    }

    /** 电子眼：只留一行胶囊（距离 + 限速）。 */
    private void updateCam(DataHub hub) {
        DataHub.Guide g = hub.guide;
        if (!hub.cameraVisible()) {
            camPill.setVisibility(GONE);
            return;
        }
        /* 用户 2026-12-21：文案与图标照卡片页 NavInfoCard.cameraLabel / applyCamIcon。
         * 「测速 200m」/「监控 500m」/「电子眼 200m」，距离不再带空格；限速已不拼。 */
        Ui.setText(camTxt, cameraLabel(g));
        String path;
        if (g.cameraType == 1015) path = IconPaths.EYE_SPEED;
        else if (g.cameraType == 1017) path = IconPaths.EYE_MONITOR;
        else path = IconPaths.EYE_GENERIC;
        camIcon.setPath(path, IconPaths.VB, IconPaths.VB, IconPaths.STROKE);
        camIcon.setColor(C_TEXT_WHITE);
        camPill.setVisibility(VISIBLE);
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
            // 高德语义 0未知/1畅通/2缓行/3拥堵/4严重；s10 哨兵段落灰
            v.setBackgroundColor(seg.status == 1 ? Palette.GRN : seg.status == 2 ? Palette.AMB
                    : seg.status == 3 ? Palette.RED : seg.status == 4 ? 0xFF8B1A1A : 0xFF9AA4B2);
            tmcBar.addView(v, Ui.lp(0, 6, Math.max(1f, seg.percent)));
        }
    }

    private static String n(String v) {
        return v == null ? "" : v.trim();
    }

    /** 与 NavInfoCard.fmtDis 同一套：「8.6km」/「460m」。 */
    private static String fmtKm(int m) {
        if (m <= 0) return "";
        return m >= 1000 ? String.format(java.util.Locale.US, "%.1fkm", m / 1000.0) : m + "m";
    }

    /** 与 NavInfoCard.arriveAt 同一套：到达时刻 HH:mm。 */
    private static String arriveAtClock(int sec) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.add(java.util.Calendar.SECOND, sec);
        return String.format(java.util.Locale.US, "%02d:%02d",
                cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE));
    }

    /** 与卡片页 NavInfoCard.cameraLabel 一致：按 CAMERA_TYPE 选「测速/监控/电子眼」+ 距离。 */
    private static String cameraLabel(DataHub.Guide g) {
        String kind;
        if (g.cameraType == 1015) kind = "测速 ";
        else if (g.cameraType == 1017) kind = "监控 ";
        else kind = "电子眼 ";
        String d = camFmtDis(g.cameraDist);
        return d.length() > 0 ? kind + d : "电子眼";
    }

    /** 与卡片页 fmtDis 一致：≥1000 走 x.xkm，否则 Nm（无空格）。 */
    private static String camFmtDis(int m) {
        if (m <= 0) return "";
        return m >= 1000 ? String.format(java.util.Locale.US, "%.1fkm", m / 1000.0) : m + "m";
    }}
