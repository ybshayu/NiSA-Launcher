package io.github.ybshayu.ns.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.ui.IconAssets;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.StrokeTextView;
import io.github.ybshayu.ns.ui.Ui;

/**
 * v2.3.0：信息页的「导航 / 巡航」区，抽成独立组件。
 *
 * <p>原来这一整块写死在 {@link NavPanels} 里（信息主页专用）。v2.3.0 之后
 * <b>卡片主页也要同一套导航区</b>，所以把它独立出来，两处共用同一个类 ——
 * 版式、坐标、门控逻辑只有一份，改动不会出现"主页和信息页不一样"。
 *
 * <p>坐标与尺寸全部是参考桌面原始值 ×2/3（本项目 1280×720 设计空间），
 * <b>一个数字都没改</b>：
 * <pre>
 *   红绿灯卡    x200 y76  147×100
 *   大导航条    x347 y68  907×136（图标框 85，动作 38 号，距离/剩余 21 号）
 *   电子眼卡    y204 水平居中，21 号，红边
 *   车道卡      x27 y204 宽 320（车道行 80 + 路况条 29 + 提示 21 号）
 * </pre>
 *
 * <p>不含时钟/天气 —— 那两块留在 {@link NavPanels}（信息页专用）。
 */
public class NavZone extends FrameLayout {

    public interface Listener {
        void onOpenNav();
    }

    /* ---------- 参考桌面原始坐标（1920×1080 空间）→ 本项目（×2/3） ---------- */
    private static final float S = 2f / 3f;

    /** 本项目状态栏高度；参考桌面的信息页 起点在它自己的状态栏（72）下面。 */
    private static final int TOP = 60;

    private static final int LEFT_X = (int) (40 * S);              // 27
    /* v1.0.5：红绿灯卡放在导航条左下方、车道卡右侧的空白处，与车道卡同排。 */
    private static final int LAMP_X = 397;
    private static final int LAMP_W = (int) (220 * S);             // 147
    /* v1.0.5：灯卡/车速卡高度加到 128（76 → 204），底边与下方车道卡、导航条底部齐平，
     * 消除中间那条 28px 留白（用户 2026-12-17 要求）。 */
    private static final int LAMP_H = 128;
    private static final int TOP_ROW_Y = TOP + (int) (24 * S);     // 76
    private static final int NAV_Y = TOP + (int) (12 * S);         // 68
    private static final int ROW2_Y = TOP + (int) (216 * S);       // 204
    /** 灯卡纵向锚点 —— 与左侧车道卡同顶。 */
    private static final int LAMP_Y = ROW2_Y;
    private static final int NAV_X = (int) (520 * S);              // 347
    private static final int NAV_W = (int) (1360 * S);             // 907
    private static final int NAV_H = (int) (204 * S);              // 136
    private static final int LANE_W = (int) (480 * S);             // 320
    /** v1.0.5：左侧大卡整体下移后的顶边（76 + 124 = 200），上方留白 124。 */
    private static final int LEFT_PANEL_Y = TOP_ROW_Y + 124;      // 200

    /* v1.0.5：卡片页实时车速圆牌 —— 与红绿灯卡并排，外面套一张同样式的玻璃卡片。
     * 卡片与红绿灯卡完全等高同顶（147×100 @ y76），圆牌 82 在卡内居中；
     * 样式照信息页车速徽章：白底 + 蓝环 + 蓝字；超过限速时白底红字红环呼吸闪烁。 */
    private static final int SPEED_D = 88;
    private static final int SPEED_CARD_W = LAMP_W;
    private static final int SPEED_CARD_H = LAMP_H;
    /* v1.0.5：顶行改成三格等分（车速 ｜ 红绿灯读秒 ｜ 限速），
     * 320 宽 = 100×3 + 10×2，圆牌缩到 88 才放得下。 */
    private static final int SLOT_W = 100;
    private static final int SLOT_GAP = 10;
    /* v1.0.5：车速卡补到灯卡腾出的左上空白（27,76），与下方车道卡左对齐、底边正好衔接。 */
    private static final int SPEED_X = LEFT_X;
    private static final int SPEED_Y = TOP_ROW_Y;
    private static final int C_SPD_WHITE = 0xFFF4F5F7;
    private static final int C_SPD_BLUE = 0xFF1F6FEB;
    private static final int C_SPD_RED = 0xFFE03A2C;

    /* v1.0.5：车道限速牌（照高德限速标志：白底圆 + 红环 + 黑字），
     * 外套一张和车速卡同款同高的玻璃卡，与车速卡并排进顶行。 */
    private static final int LIMIT_X = 200;
    private static final int LIMIT_Y = TOP_ROW_Y;
    private static final int LIMIT_D = 88;
    private static final int C_LIM_INK = 0xFF16181C;

    private static final int TS_NAV_ACT = (int) (58 * S);          // 38
    private static final int TS_NAV_DIST = (int) (32 * S);         // 21
    private static final int TS_INFO = (int) (32 * S);             // 21
    private static final int TS_LANE_TIP = (int) (32 * S);         // 21

    private final ImageView navIcon;
    /** v2.4.0：导航条整块（空闲时隐藏）。 */
    private final LinearLayout navStrip;
    /** 导航文字列（v1.0.2 方案 B：白字+深描边，不再挂衬底框）。 */
    private LinearLayout navTxt;
    /** 方案 B：三行导航文字是描边控件；infoCard 在红色玻璃底上，仍是普通 TextView。 */
    private final StrokeTextView navAct, navDist, navRemain;
    private final TextView infoCard;
    /** v1.0.5：路况说明文字（剩余距离 · 前方拥堵），挂在信息条下方。 */
    private final TextView tmcTipTxt;
    private final LampSlotView lamp;
    private final LinearLayout laneBox, laneRow;
    private final TextView laneTip;
    private final TmcBarView tmcBar;

    /** v1.0.5：卡片页实时车速卡（玻璃卡片 + 白圆牌，用户 2026-12-17 指定）。 */
    private final FrameLayout speedCard;
    private final FrameLayout speedBadge;
    private final TextView speedNum;
    /** v1.0.6：车速圆牌里的「km/h」小字（跟随数字变色）。 */
    private final TextView speedUnit;
    private final GradientDrawable speedBg;
    private ValueAnimator speedPulse;
    private boolean speeding;
    /* v1.0.5：车道限速牌 */
    private final FrameLayout limitCard;
    private final FrameLayout limitBadge;
    private final TextView limitNum;

    /** v1.0.5：导航模块三块卡片的底，透明度可调时要重设。 */
    private FrameLayout navIconBox;
    /** v1.0.5：左侧一整张玻璃大卡的底 —— 车速、限速、车道三块共用这一层。 */
    private GradientDrawable leftPanelBg;
    private FrameLayout leftPanel;

    private Listener listener;
    private int lastLaneCount = -1;
    private boolean lastLaneAdv[] = new boolean[0];
    private int lastLaneIcons[] = new int[0];
    private int lastNavIconRes = Integer.MIN_VALUE;
    private int lastTmcHash = Integer.MIN_VALUE;

    public NavZone(Context c) {
        super(c);

        /* ---- 顶行中间：红绿灯读秒（无读秒时整格隐藏，挂进 leftPanel，见构造末尾）---- */
        lamp = new LampSlotView(c);

        /* ---- 顶部右：大导航条（参考桌面: x520 y12 1360x204，图标框 128）---- */
        LinearLayout nav = Ui.row(c);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout navIconBox = Ui.frame(c);
        navIconBox.setBackground(Ui.glass((int) (34 * S), Palette.navCard(), Palette.CARD_BD));
        this.navIconBox = navIconBox;
        navIcon = new ImageView(c);
        navIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        navIcon.setImageResource(IconAssets.hero(9));
        navIconBox.addView(navIcon, Ui.flGravity((int) (84 * S), (int) (84 * S), Gravity.CENTER));
        nav.addView(navIconBox, Ui.lpm((int) (128 * S), (int) (128 * S), 0, 0, 0,
                (int) (26 * S), 0));

        navTxt = Ui.col(c);
        navTxt.setGravity(Gravity.CENTER_VERTICAL);
        /* v1.0.2 方案 B：白字 + 深色实心描边（用户拍板，Google Maps 标注风格）。
         * 三个导航 TextView 全部换成 StrokeTextView：白色正文永远不变，
         * 深色锐边轮廓提供任何壁纸上的对比，没有阴影光晕。
         * 副文字不再用 View alpha（会连描边一起淡化），改用 85% 白填充色。 */
        navAct = strokeText(c, "未在导航", TS_NAV_ACT, true, 0xFFFFFFFF);
        navAct.setSingleLine(true);
        navAct.setEllipsize(android.text.TextUtils.TruncateAt.END);
        navTxt.addView(navAct);
        navDist = strokeText(c, "点击进入导航", TS_NAV_DIST, false, 0xD9F2F5F9);
        navDist.setSingleLine(true);
        navDist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        navTxt.addView(navDist, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (8 * S), 0, 0, 0));
        navRemain = strokeText(c, "", TS_NAV_DIST, false, 0xD9F2F5F9);
        navRemain.setSingleLine(true);
        navRemain.setEllipsize(android.text.TextUtils.TruncateAt.END);
        navRemain.setVisibility(GONE);
        navTxt.addView(navRemain, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (4 * S), 0, 0, 0));
        nav.addView(navTxt, Ui.lpm(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f, 0, 0,
                (int) (30 * S), 0));

        nav.setClickable(true);
        nav.setFocusable(true);
        nav.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onOpenNav();
            }
        });
        /* v1.0.5：导航条（箭头 + 路名）整体搬到左卡正上方，
         * 左缘与左卡对齐（27），底边正好贴住左卡顶（200），即 64 → 200。 */
        addView(nav, Ui.flpm(NAV_W, NAV_H, Gravity.TOP | Gravity.START,
                LEFT_X, LEFT_PANEL_Y - NAV_H, 0, 0));
        navStrip = nav;

        /* ---- 电子眼/巡航信息条 ----
         * v1.0.5：从导航文字下方挪到左侧车道卡顶部，宽度跟卡走。
         * 用户第二轮要求：既然已经放进卡里，就不要再叠一层玻璃底，直接共用车道卡的底。 */
        infoCard = Ui.shadowText(c, "", TS_INFO, Palette.TX, true);
        infoCard.setSingleLine(true);
        infoCard.setEllipsize(android.text.TextUtils.TruncateAt.END);
        infoCard.setGravity(Gravity.CENTER);
        infoCard.setBackground(null);
        infoCard.setPadding((int) (16 * S), (int) (10 * S), (int) (16 * S), (int) (10 * S));
        infoCard.setVisibility(GONE);

        /* ---- 第二行左：车道卡（参考桌面: x40 y216 w480，车道行 + 路况条 + 提示）---- */
        laneBox = Ui.col(c);
        laneBox.setGravity(Gravity.CENTER_HORIZONTAL);
        /* v1.0.5：车道卡不再自带玻璃底，统一由外层 leftPanel 那张大卡提供。 */
        laneBox.setBackground(null);
        laneBox.setPadding((int) (24 * S), (int) (14 * S), (int) (24 * S), (int) (9 * S));
        laneBox.setVisibility(GONE);

        /* v1.0.5：信息条作为车道卡的第一行（卡顶），卡随它自适应高度。 */
        laneBox.addView(infoCard, Ui.lpm(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, (int) (10 * S)));

        /* v1.0.5：路况条下方那行「剩余距离 · 前方拥堵」按用户要求上移，
         * 挂到「前方测速 / 限速」信息条的正下方、车道图标上方。 */
        tmcTipTxt = Ui.shadowText(c, "", (int) (28 * S), Palette.TX, true);
        tmcTipTxt.setSingleLine(true);
        tmcTipTxt.setGravity(Gravity.CENTER);
        tmcTipTxt.setVisibility(GONE);
        laneBox.addView(tmcTipTxt, Ui.lpm(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));

        laneRow = Ui.row(c);
        laneRow.setGravity(Gravity.CENTER_VERTICAL);
        laneBox.addView(laneRow, Ui.lpm(LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (102 * S), 0, (int) (4 * S), 0, 0, 0));

        tmcBar = new TmcBarView(c);
        /* 提示文字已上移，条子这里只留彩色带，不再自己画字（否则文字会重复）。 */
        tmcBar.setBarOnly(true);
        laneBox.addView(tmcBar, Ui.lpm(LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (38 * S), 0, (int) (5 * S), 0, 0, 0));

        laneTip = Ui.text(c, "", TS_LANE_TIP, Palette.TX, true);
        laneBox.addView(laneTip, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (6 * S), 0, 0, 0));
        /* v1.0.5：车道卡挂进左侧大卡 leftPanel（末尾统一组装），不再直接挂到 NavZone。 */

        /* ---- 顶部中间：实时车速卡（白圆牌；玻璃底改为共用 leftPanel）---- */
        speedCard = Ui.frame(c);
        speedCard.setBackground(null);

        speedBadge = Ui.frame(c);
        speedBg = new GradientDrawable();
        speedBg.setShape(GradientDrawable.OVAL);
        speedBg.setColor(C_SPD_WHITE);
        speedBg.setStroke(6, C_SPD_BLUE);
        speedBadge.setBackground(speedBg);
        /* v1.0.5：字号跟右侧限速牌对齐（42 → 46），用户 2026-12-17 要求，只改字号。 */
        /* v1.0.6：按用户给的参考图，数字下方补一行「km/h」小字。 */
        LinearLayout spdCol = Ui.col(c);
        spdCol.setGravity(Gravity.CENTER);
        speedNum = Ui.text(c, "—", 40, C_SPD_BLUE, true);
        speedNum.setGravity(Gravity.CENTER);
        speedNum.setIncludeFontPadding(false);
        /* 与卡片主页 NavInfoCard 一致：数字单独下移一点，「km/h」不动。 */
        speedNum.setTranslationY(5f);
        spdCol.addView(speedNum, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0f, 0, 7, 0, 0));
        speedUnit = Ui.text(c, "km/h", 13, C_SPD_BLUE, false);
        speedUnit.setGravity(Gravity.CENTER);
        speedUnit.setIncludeFontPadding(false);
        spdCol.addView(speedUnit, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0f, 0, 3, 0, 0));
        speedBadge.addView(spdCol, new LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT));
        speedCard.addView(speedBadge, Ui.flGravity(SPEED_D, SPEED_D, Gravity.CENTER));
        speedCard.setVisibility(GONE);

        /* ---- v1.0.5：车道限速牌（白底 + 红环 + 黑字），不单独套玻璃底 ---- */
        limitCard = Ui.frame(c);
        limitCard.setBackground(null);

        limitBadge = Ui.frame(c);
        GradientDrawable limitBg = new GradientDrawable();
        limitBg.setShape(GradientDrawable.OVAL);
        limitBg.setColor(C_SPD_WHITE);
        limitBg.setStroke(8, C_SPD_RED);
        limitBadge.setBackground(limitBg);
        limitNum = Ui.text(c, "—", 40, C_LIM_INK, true);
        limitNum.setGravity(Gravity.CENTER);
        limitNum.setIncludeFontPadding(false);
        limitBadge.addView(limitNum, new LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT));
        limitCard.addView(limitBadge, Ui.flGravity(LIMIT_D, LIMIT_D, Gravity.CENTER));
        limitCard.setVisibility(GONE);

        /* ---- v1.0.5：左侧一整张玻璃大卡 ----
         * 用户要求「限速和时速不要各一张卡，设计成一整张大的」：
         * 车速、限速并排占顶行 128，车道卡紧接其下，三块共用这一张玻璃底。 */
        leftPanel = Ui.frame(c);
        leftPanelBg = Ui.glass(19, Palette.navCard(), Palette.CARD_BD);
        leftPanel.setBackground(leftPanelBg);
        /* 顶行三牌走水平流式：中间读秒格 GONE 时自动收起，左右车速/限速紧挨并居中，
         * 不在中间预留空白（v1.0.6 用户要求）。 */
        LinearLayout badgeRow = Ui.row(c);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.CENTER_HORIZONTAL);
        badgeRow.addView(speedCard, Ui.lpm(SLOT_W, SPEED_CARD_H, 0f, 0, 0, 0, 0));
        badgeRow.addView(lamp, Ui.lpm(SLOT_W, SPEED_CARD_H, 0f, SLOT_GAP, 0, 0, 0));
        badgeRow.addView(limitCard, Ui.lpm(SLOT_W, SPEED_CARD_H, 0f, SLOT_GAP, 0, 0, 0));
        leftPanel.addView(badgeRow, Ui.flpm(LANE_W, SPEED_CARD_H,
                Gravity.TOP | Gravity.START, 0, 0, 0, 0));
        leftPanel.addView(laneBox, Ui.flpm(LANE_W, LinearLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START, 0, LAMP_H, 0, 0));
        leftPanel.setVisibility(GONE);
        /* v1.0.5：左侧大卡整体下移 124（76 → 200），上方腾出 124 给导航信息；
         * 底边落在 520，正好接在左下天气块上沿，不与它重叠。 */
        addView(leftPanel, Ui.flpm(LANE_W, LinearLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START, LEFT_X, LEFT_PANEL_Y, 0, 0));
    }

    /** 左侧大卡：只要车速 / 限速 / 车道有一块要显示，整张卡就显示。 */
    private void syncLeftPanel() {
        if (leftPanel == null) return;
        boolean any = speedCard.getVisibility() == VISIBLE
                || limitCard.getVisibility() == VISIBLE
                || laneBox.getVisibility() == VISIBLE;
        leftPanel.setVisibility(any ? VISIBLE : GONE);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** v1.0.5：设置页改了「导航卡不透明度」，三块卡底一起重设。 */
    public void applyNavAlpha() {
        int fill = Palette.navCard();
        if (leftPanelBg != null) leftPanelBg.setColor(fill);
        if (navIconBox != null) {
            navIconBox.setBackground(Ui.glass((int) (34 * S), fill, Palette.CARD_BD));
        }
        if (lamp != null) lamp.invalidate();   // TrafficLampView 每帧读 Palette.navCard()
        invalidate();
    }

    /**
     * 导航 / 巡航 / 空闲三态 + 车道 + 红绿灯 + 路况 + 电子眼。
     *
     * <p><b>v2.4.0</b>：导航条（大图标 + 路名那块）改由状态机控制可见性 ——
     * 「进入看内容、退出看车动」：
     * <ul>
     *   <li>没开高德 → 从未激活 → 整块隐藏（不再出现「未导航 / 巡航中」占位）</li>
     *   <li>行驶中广播断流 → <b>不消失</b>（车还在动就保持最后一帧）</li>
     *   <li>车停满 10 秒 / 熄火 / 断流 3 分钟且高德明确非巡航 → 隐藏</li>
     * </ul>
     * 车道卡、红绿灯卡、路况条、电子眼卡的判据<b>一个都没动</b>，
     * 且都在本方法末尾照常每帧执行（不能因为导航条隐藏就跳过）。
     */
    public void updateNav(DataHub hub) {
        if (!userEnabled) {                // 用户关掉了这一页的导航信息
            lastVis = -1;
            return;
        }
        DataHub.Guide g = hub.guide;
        boolean navigating = hub.navigating();

        /* ---- 导航条：可见性 / 陈旧淡化，由状态机决定 ---- */
        int vis = navVisibility(hub, g);
        lastVis = vis;
        navStrip.setVisibility(vis < 0 ? GONE : VISIBLE);
        navStrip.setAlpha(vis == 0 ? 0.7f : 1f);

        if (vis > 0 && navigating) {
            boolean arriving = g.icon == 15;
            String dis = fmtDis(g.segRemainDis);
            if (arriving) {
                setNavIcon(IconAssets.hero(9));
                Ui.setText(navAct, "即将到达 " + n(g.nextRoad));
                Ui.setText(navDist, dis.length() > 0 ? "前方 " + dis : "");
            } else {
                int navI = g.newIcon >= 0 ? g.newIcon : g.icon;
                int rb = IconAssets.roundabout(navI, g.roundaboutNum);
                if (rb != 0) {
                    /* 环岛出口:RoundaboutPainter 绘制(三页同源) */
                    setNavIconBitmap(io.github.ybshayu.ns.ui.RoundaboutPainter.bitmap(
                            g.roundaboutNum, navIconSizePx(), navIconTint()));
                } else {
                    setNavIcon(IconAssets.hero(navI));
                }
                String rbTxt = IconPaths.roundaboutText(navI, g.roundaboutNum);
                Ui.setText(navAct, "进入 " + n(g.nextRoad) + (rbTxt.length() > 0 ? " · " + rbTxt : ""));
                StringBuilder sb = new StringBuilder();
                if (dis.length() > 0) sb.append("前方 ").append(dis);
                if (n(g.curRoad).length() > 0) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(g.curRoad);
                }
                if (n(g.nextNextRoad).length() > 0) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append("随后 · ").append(g.nextNextRoad);
                }
                Ui.setText(navDist, sb.toString());
            }
        } else if (vis > 0) {
            /* 巡航态：有路名才更新；没有就保留上一帧，绝不写「未导航」占位。 */
            String road = g.cruiseRoadFresh() && n(g.cruiseRoad).length() > 0
                    ? g.cruiseRoad : n(g.curRoad);
            if (road.length() > 0) {
                setNavIcon(IconAssets.hero(9));
                Ui.setText(navAct, road);
                Ui.setText(navDist, "巡航中");
            }
        }

        if (vis > 0) {
            String rt = NavCard.routeRemainText(g);
            if (rt.length() > 0 && g.routeRemainTime > 0) {
                rt += " · " + arriveAt(g.routeRemainTime) + " 到达";
            }
            Ui.setText(navRemain, rt);
            navRemain.setVisibility(navigating && rt.length() > 0 ? VISIBLE : GONE);
        }

        /* ---- 以下四项与导航条无关：无论导航条显不显示，每帧都要跑 ---- */
        setInfoCard(cameraTip(hub));
        updateLanes(hub);
        updateLamp(hub);
        updateTmc(hub, navigating);
        updateSpeed(hub);
        updateLimit(hub);
        syncLeftPanel();
    }

    /** 限速牌：跟随导航模块整体显隐；模块空闲（lastVis<0）时一并收起，不再单独漏出。
     * 导航/巡航在跑但没给限速时留「—」占位（与卡片主页一致）。 */
    private void updateLimit(DataHub hub) {
        if (lastVis < 0) {
            limitCard.setVisibility(GONE);
            return;
        }
        int lim = hub.guide.limitedSpeed;
        if (lim <= 0) {
            limitCard.setVisibility(VISIBLE);
            Ui.setText(limitNum, "—");
            return;
        }
        limitCard.setVisibility(VISIBLE);
        Ui.setText(limitNum, String.valueOf(lim));
    }

    /* ================= v1.0.5：卡片页实时车速圆牌 =================
     * 与信息页 NavInfoCard 的车速徽章同一套判据和配色（用户 2026-12-17 要求）：
     *   车速 ≤ 限速 → 白底 + 蓝字 + 蓝环，静态；
     *   车速 > 限速 → 白底 + 红字 + 红环，底色白↔浅红、描边 6→12 呼吸（560ms）。
     * 车速取车辆总线，没数据回落高德的 CUR_SPEED。 */

    private void updateSpeed(DataHub hub) {
        /* 跟随导航模块整体显隐：模块空闲时车速牌一并收起，不单独漏出。 */
        if (lastVis < 0) {
            speedCard.setVisibility(GONE);
            setSpeedStyle(false);
            return;
        }
        DataHub.Guide g = hub.guide;
        int spd = hub.car.speed >= 0 ? hub.car.speed : g.curSpeed;
        if (spd < 0) {
            speedCard.setVisibility(GONE);
            setSpeedStyle(false);
            return;
        }
        speedCard.setVisibility(VISIBLE);
        Ui.setText(speedNum, String.valueOf(spd));
        int lim = g.limitedSpeed;
        setSpeedStyle(lim > 0 && spd > lim);
    }

    private void setSpeedStyle(boolean over) {
        if (over == speeding) return;
        speeding = over;
        if (over) {
            speedNum.setTextColor(C_SPD_RED);
            speedUnit.setTextColor(C_SPD_RED);
            if (speedPulse == null) {
                speedPulse = ValueAnimator.ofFloat(0f, 1f);
                speedPulse.setDuration(560);
                speedPulse.setRepeatCount(ValueAnimator.INFINITE);
                speedPulse.setRepeatMode(ValueAnimator.REVERSE);
                speedPulse.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator a) {
                        float t = (Float) a.getAnimatedValue();
                        speedBg.setColor(Palette.mix(C_SPD_WHITE, 0xFFFFD9D3, t));
                        speedBg.setStroke(6 + Math.round(6f * t), C_SPD_RED);
                    }
                });
            }
            speedPulse.start();
        } else {
            if (speedPulse != null) {
                speedPulse.cancel();
                speedPulse = null;
            }
            speedBg.setStroke(6, C_SPD_BLUE);
            speedBg.setColor(C_SPD_WHITE);
            speedNum.setTextColor(C_SPD_BLUE);
            speedUnit.setTextColor(C_SPD_BLUE);
        }
    }

    /* ================= v2.4.0：导航条可见性状态机 ================= */

    private static final int ST_IDLE = 0, ST_ACTIVE = 1;
    /** 内容陈旧阈值（与 Guide.fresh 的 30 秒对齐）：超过就淡化。 */
    private static final long STALE_AFTER_MS = 30000L;
    /** 车停多久才判退出（避免红灯 60 秒就把导航条收掉）。 */
    private static final long STOP_EXIT_MS = 10000L;
    /** 强退兜底：断流 3 分钟 + 高德明确说不在导航/巡航。 */
    private static final long HARD_EXIT_MS = 180000L;
    /** 低于这个车速算「没在动」。 */
    private static final int MOVE_KMH = 3;

    /* v2.4.4：用户在设置里关掉「显示导航/巡航信息」时整块不显示也不刷新。 */
    private boolean userEnabled = true;

    /** v1.1.0：信息页换成 NavInfoCard 后，复用本类的可见性状态机，这里给出最近一次的判定。 */
    private int lastVis = -1;

    /** @return -1 隐藏 / 0 陈旧 / 1 新鲜（与本类 updateNav 内部判据完全同源）。 */
    public int lastVisibility() {
        return lastVis;
    }

    /** 设置页开关：整块导航区（导航条 + 红绿灯 + 车道 + 路况 + 电子眼）是否显示。 */
    public void setUserEnabled(boolean on) {
        userEnabled = on;
        if (!on) {
            lastVis = -1;
            hideAll();
        }
    }

    /** 关闭时把所有子块收掉（否则会停在最后一次可见的状态）。 */
    private void hideAll() {
        navStrip.setVisibility(GONE);
        lamp.setVisibility(GONE);
        infoCard.setVisibility(GONE);
        laneBox.setVisibility(GONE);
        tmcBar.hide();
        tmcBar.setVisibility(GONE);
        tmcTipTxt.setVisibility(GONE);
        speedCard.setVisibility(GONE);
        setSpeedStyle(false);
        limitCard.setVisibility(GONE);
        leftPanel.setVisibility(GONE);
        lastLaneCount = -1;
        lastTmcHash = Integer.MIN_VALUE;
        navState = ST_IDLE;
        stoppedSince = 0;
    }

    /** v2.5.0：壁纸上半屏偏亮时，导航条大字切成深色（否则白字糊在浅色壁纸上）。 */
    private boolean textLight;

    public void setTextLight(boolean light) {
        /* v1.0.2 方案 B：白字+深描边在任何壁纸上都成立，不再按壁纸亮度切字色。
         * 方法保留（HomeActivity/信息页仍在调用），行为变为空操作。 */
        textLight = light;
    }

    /**
     * 导航文字 = 白字 + 深色实心描边（v1.0.2 方案 B，用户拍板）。
     *
     * <p>演进史：v1.0.1 阴影 → v1.0.2 首版"去阴影+白框"被否 → C 方案"阴影+条带判色"
     * 仍被反馈"糊、不直观" → 用户从网页对比里选定 B（Google Maps 标注风格）。
     *
     * <p>为什么 B 能根治：描边是**实心锐边**，没有阴影的光晕扩散；
     * 深色轮廓提供与任何壁纸的对比，白色正文在任何背景上都亮；
     * 不再需要按壁纸亮度切换字色（判色错误导致的"深字压暗底"问题一并消失）。
     * 描边功率：主行 3px、副行 2px（设计空间），描边色 0xFF080C12。
     */
    private StrokeTextView strokeText(Context c, String s, float px, boolean bold, int fill) {
        StrokeTextView t = new StrokeTextView(c);
        t.setText(s);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
        t.setTextColor(fill);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setIncludeFontPadding(false);
        /* 主行 38 号字墨高 47px（×1.5 物理），3px 描边视觉权重正好；
         * 副行 21 号字较小，2px 描边不糊成团。 */
        t.setStroke(0xFF080C12, bold ? 3f : 2f);
        return t;
    }

    private int navState = ST_IDLE;
    private long lastContentAt;
    private long stoppedSince;

    /**
     * 导航条可见性：「进入看内容，退出看车动」。
     *
     * <p>为什么不能只看广播新鲜度：高德切后台/息屏/隧道丢帧时，60021 与 10001 会断流，
     * 单一「超时即消失」的判据会让导航条在行驶中突然闪没（用户 2026-11-07 明确不接受）。
     * 这里用**双通道**：高德广播决定「进不进入」，车辆诊断通道（2 秒轮询的车速）决定
     * 「退不退出」—— 车还在跑就保持最后一帧，只是内容陈旧时轻微淡化（业界共识：
     * 可以保留最后值，但不能无声冻结）。
     *
     * @return -1 = 隐藏；0 = 保持但陈旧（文字不动、alpha 0.7）；1 = 新鲜，照常更新文字
     */
    private int navVisibility(DataHub hub, DataHub.Guide g) {
        long now = android.os.SystemClock.elapsedRealtime();

        boolean hasNav = g.fresh() && (g.icon > 0 || g.routeRemainDis > 0);
        boolean hasCruise = g.cruiseRoadFresh() && g.cruiseRoad != null && g.cruiseRoad.length() > 0;
        /* 10019 的显式状态作为第三路进入条件。
         * v2.8.0 修正：只认 15(导航中)，不再认 40(巡航)。
         * 根因：高德停车时也一直报 40，但启动头两分钟不推路名（实测 60021 每分钟仅 1 次），
         * 于是导航条整条被显示、文案却停在构造时的初始值「未在导航 / 点击进入导航」。
         * 巡航只要真有路名，会由下面的 hasCruise 触发，不受这条影响。 */
        boolean amapActive = g.amapState == 15
                && now - g.amapStateAt < 60000L;
        boolean hasContent = hasNav || hasCruise || amapActive;

        /* 车在不在动：诊断通道的实时车速（2 秒轮询）优先；
         * v2.4.3 修正：guide.curSpeed 是**最后一帧**的高德车速，断流后会一直停在旧值，
         * 不判新鲜就会把「已停车」误判成「还在跑」（实测停车 23 秒导航条仍不消失）。 */
        boolean moving = hub.car.speed >= MOVE_KMH
                || (g.fresh() && g.curSpeed >= MOVE_KMH);
        boolean accOff = hub.car.updatedMs > 0 && !hub.car.acc;

        if (hasContent) {
            navState = ST_ACTIVE;
            lastContentAt = now;
            stoppedSince = 0;
            return 1;
        }
        if (navState == ST_IDLE) return -1;

        /* ---- 已激活但没有新内容：先看车还动不动 ---- */
        if (accOff) {
            navState = ST_IDLE;
            stoppedSince = 0;
            return -1;
        }
        if (moving) {
            stoppedSince = 0;               // 车在动 → 保持，不因广播断流消失
        } else {
            if (stoppedSince == 0) stoppedSince = now;
            if (now - stoppedSince >= STOP_EXIT_MS) {
                navState = ST_IDLE;
                stoppedSince = 0;
                return -1;
            }
        }

        /* 强退兜底：断流够久，且高德明确报了「不在导航也不在巡航」。 */
        boolean amapSaysOff = g.amapState >= 0 && g.amapState != 15 && g.amapState != 40
                && now - g.amapStateAt < 60000L;
        if (now - lastContentAt >= HARD_EXIT_MS && amapSaysOff) {
            navState = ST_IDLE;
            stoppedSince = 0;
            return -1;
        }

        return now - lastContentAt >= STALE_AFTER_MS ? 0 : 1;
    }

    private void setNavIcon(int res) {
        if (res != lastNavIconRes) {
            lastNavIconRes = res;
            navIcon.setImageBitmap(null);
            navIcon.setImageResource(res);
        }
    }

    private void setNavIconBitmap(android.graphics.Bitmap bmp) {
        lastNavIconRes = -1;
        navIcon.setImageBitmap(bmp);
    }

    /** 环岛位图尺寸:跟随 navIcon 的布局尺寸(首帧后有效;首帧前用 200 缺省)。 */
    private int navIconSizePx() {
        int s = navIcon.getWidth();
        return s > 0 ? s : 200;
    }

    private int navIconTint() {
        return io.github.ybshayu.ns.ui.Palette.TX;
    }

    private static String fmtDis(int m) {
        if (m <= 0) return "";
        return m >= 1000 ? String.format(java.util.Locale.US, "%.1fkm", m / 1000.0) : m + "m";
    }

    /** 剩余秒数 → 到达时刻 HH:mm（与 NavInfoCard 同一规则）。 */
    private static String arriveAt(int sec) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.SECOND, sec);
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }

    /** 车道箭头着色，与信息页新卡同一规则：推荐车道纯白、普通车道白色降到 55%。
     *  land_N 线条抗锯齿后单像素不透明度只有约七成，所以按层数叠绘把 alpha 复合推高
     *  （推荐 3 层 ≈ 0.97，普通 2 层在 55% 上 ≈ 0.62），否则会透出底色、白不起来。 */
    private android.graphics.drawable.Drawable laneIcon(int res, int color, int layers) {
        android.graphics.drawable.Drawable[] ly =
                new android.graphics.drawable.Drawable[layers];
        for (int k = 0; k < layers; k++) {
            ly[k] = getResources().getDrawable(res);
            ly[k].setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        return new android.graphics.drawable.LayerDrawable(ly);
    }

    private void updateLanes(DataHub hub) {
        DataHub.Lane[] lanes = hub.lanes;
        boolean laneLive = hub.laneVisible();
        if (!laneLive) {
            lastLaneCount = -1;
            /* v1.0.5：信息条并进车道卡顶部后，没车道数据时只收掉车道内容，
             * 别把「前方测速 · 限速」一起吞掉（测速点常在没车道数据的路段）。 */
            laneRow.setVisibility(GONE);
            tmcBar.setVisibility(GONE);
            laneTip.setVisibility(GONE);
            laneBox.setVisibility(infoCard.getVisibility() == VISIBLE ? VISIBLE : GONE);
            return;
        }
        laneRow.setVisibility(VISIBLE);
        tmcBar.setVisibility(VISIBLE);
        laneTip.setVisibility(VISIBLE);
        laneBox.setVisibility(VISIBLE);
        int n = Math.min(8, lanes.length);

        boolean changed = n != lastLaneCount;
        if (!changed) {
            for (int i = 0; i < n; i++) {
                if (lanes[i].backIcon != lastLaneIcons[i] || lanes[i].advised != lastLaneAdv[i]) {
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
            for (int i = 0; i < n; i++) {
                if (i > 0) {
                    View sep = new View(getContext());
                    sep.setBackgroundColor(0x2EFFFFFF);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(2, (int) (40 * S));
                    slp.leftMargin = (int) (8 * S);
                    slp.rightMargin = (int) (8 * S);
                    slp.gravity = Gravity.CENTER_VERTICAL;
                    laneRow.addView(sep, slp);
                }
                FrameLayout cell = Ui.frame(getContext());
                ImageView iv = new ImageView(getContext());
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                cell.addView(iv, new FrameLayout.LayoutParams((int) (64 * S), (int) (84 * S),
                        Gravity.CENTER));
                laneRow.addView(cell, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.MATCH_PARENT, 1f));

                lastLaneIcons[i] = lanes[i].backIcon;
                lastLaneAdv[i] = lanes[i].advised;
                boolean adv = lanes[i].advised;
                iv.setImageDrawable(laneIcon(IconAssets.lane(lanes[i].backIcon),
                        adv ? 0xFFFFFFFF : 0x8CFFFFFF, adv ? 5 : 2));
            }
        }
        StringBuilder advised = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (lanes[i].advised) {
                if (advised.length() > 0) advised.append("、");
                advised.append(i + 1);
            }
        }
        Ui.setText(laneTip, advised.length() > 0
                ? "请走第 " + advised + " 车道" : "按高德路线方向行驶");
    }

    /** 顶行中间格：只有在有红绿灯读秒时才显示；没有读秒时整格隐藏，不再回退路况 / 待机呼吸。 */
    private void updateLamp(DataHub hub) {
        DataHub.TrafficLight tl = hub.tl;
        if (hub.tlVisible()) {
            lamp.setVisibility(VISIBLE);
            lamp.setLamp(tl.status == 1, tl.leftNow());
            return;
        }
        lamp.setVisibility(GONE);
    }

    /** 取本段路况里最严重的一档：1 畅通 / 2 缓行 / 3-4 拥堵；没有数据返回 0。 */
    private static int worstTraffic(DataHub hub) {
        DataHub.Tmc t = hub.tmc;
        if (t == null || !t.fresh() || !t.enabled || t.segs == null) return 0;
        int worst = 0;
        for (int i = 0; i < t.segs.length; i++) {
            int s = t.segs[i].status;
            if (s >= 1 && s <= 4 && s > worst) worst = s;
        }
        return worst;
    }

    private void updateTmc(DataHub hub, boolean navigating) {
        DataHub.Tmc t = hub.tmc;
        if (!navigating || !t.fresh() || !t.enabled || t.segs == null || t.segs.length == 0) {
            tmcBar.hide();
            tmcBar.setVisibility(GONE);
            tmcTipTxt.setVisibility(GONE);
            lastTmcHash = Integer.MIN_VALUE;
            return;
        }
        int n = t.segs.length;
        int h = t.residualDis;
        for (int i = 0; i < n; i++) {
            DataHub.TmcSeg seg = t.segs[i];
            h = h * 31 + seg.status * 7 + seg.percent * 13 + seg.number;
        }
        if (h == lastTmcHash) {
            tmcBar.setVisibility(VISIBLE);
            tmcTipTxt.setVisibility(tmcTipTxt.getText().length() > 0 ? VISIBLE : GONE);
            return;
        }
        lastTmcHash = h;
        int[] st = new int[n];
        float[] ra = new float[n];
        float sum = 0f;
        int worst = 0;
        for (int i = 0; i < n; i++) {
            DataHub.TmcSeg seg = t.segs[i];
            st[i] = seg.status;
            ra[i] = seg.percent > 0 ? seg.percent : Math.max(1, seg.distance);
            sum += ra[i];
            if (seg.status >= 1 && seg.status <= 4 && seg.status > worst) worst = seg.status;
        }
        if (sum <= 0f) {
            tmcBar.hide();
            tmcBar.setVisibility(GONE);
            tmcTipTxt.setVisibility(GONE);
            lastTmcHash = Integer.MIN_VALUE;
            return;
        }
        tmcBar.setVisibility(VISIBLE);
        /* 条子只画彩色带，说明文字挂到上面的独立一行。 */
        tmcBar.setSegments(st, ra, "");
        String tip = tmcTip(worst, t.residualDis);
        tmcTipTxt.setText(tip);
        tmcTipTxt.setVisibility(tip.length() > 0 ? VISIBLE : GONE);
    }

    private static String tmcTip(int worst, int residualDis) {
        String kind = worst >= 3 ? "前方拥堵" : worst == 2 ? "前方缓行" : "一路畅通";
        String d = fmtDis(residualDis);
        return d.length() > 0 ? d + " · " + kind : kind;
    }

    private void setInfoCard(String text) {
        if (text == null || text.length() == 0) {
            if (infoCard.getVisibility() != GONE) {
                infoCard.setText("");
                infoCard.setVisibility(GONE);
            }
            return;
        }
        if (!text.equals(infoCard.getText().toString())) infoCard.setText(text);
        infoCard.setVisibility(VISIBLE);
    }

    private static String cameraTip(DataHub hub) {
        DataHub.Guide g = hub.guide;
        if (!hub.driving()) return "";
        /* 车速、限速都已各有单独的显示块（左上圆牌 / 限速牌），这里只留电子眼提示。 */
        if (!g.cameraFresh()) return "";
        StringBuilder sb = new StringBuilder();
        {
            String kind;
            if (g.cameraType == 1015) kind = "前方测速";
            else if (g.cameraType == 1017) kind = "前方监控";
            else kind = "前方电子眼";
            sb.append(kind);
            String cd = fmtDis(g.cameraDist);
            if (cd.length() > 0) sb.append(' ').append(cd);
            if (g.limitedSpeed > 0) sb.append(" · 限速").append(g.limitedSpeed);
        }
        return sb.toString();
    }
}
