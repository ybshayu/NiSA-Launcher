package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.ui.IconAssets;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Palette;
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
    private static final int LAMP_X = (int) (300 * S);             // 200
    private static final int LAMP_W = (int) (220 * S);             // 147
    private static final int LAMP_H = (int) (150 * S);             // 100
    private static final int TOP_ROW_Y = TOP + (int) (24 * S);     // 76
    private static final int NAV_Y = TOP + (int) (12 * S);         // 68
    private static final int ROW2_Y = TOP + (int) (216 * S);       // 204
    private static final int NAV_X = (int) (520 * S);              // 347
    private static final int NAV_W = (int) (1360 * S);             // 907
    private static final int NAV_H = (int) (204 * S);              // 136
    private static final int LANE_W = (int) (480 * S);             // 320

    private static final int TS_NAV_ACT = (int) (58 * S);          // 38
    private static final int TS_NAV_DIST = (int) (32 * S);         // 21
    private static final int TS_INFO = (int) (32 * S);             // 21
    private static final int TS_LANE_TIP = (int) (32 * S);         // 21

    private final ImageView navIcon;
    /** v2.4.0：导航条整块（空闲时隐藏）。 */
    private final LinearLayout navStrip;
    private final TextView navAct, navDist, navRemain, infoCard;
    private final TrafficLampView lamp;
    private final LinearLayout laneBox, laneRow;
    private final TextView laneTip;
    private final TmcBarView tmcBar;

    private Listener listener;
    private int lastLaneCount = -1;
    private boolean lastLaneAdv[] = new boolean[0];
    private int lastLaneIcons[] = new int[0];
    private int lastNavIconRes = Integer.MIN_VALUE;
    private int lastTmcHash = Integer.MIN_VALUE;

    public NavZone(Context c) {
        super(c);

        /* ---- 顶部左：红绿灯卡（参考桌面: x300 y24 220x150，紧贴时钟右边）---- */
        lamp = new TrafficLampView(c);
        lamp.setVisibility(GONE);
        addView(lamp, Ui.flpm(LAMP_W, LAMP_H, Gravity.TOP | Gravity.START,
                LAMP_X, TOP_ROW_Y, 0, 0));

        /* ---- 顶部右：大导航条（参考桌面: x520 y12 1360x204，图标框 128）---- */
        LinearLayout nav = Ui.row(c);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout navIconBox = Ui.frame(c);
        navIconBox.setBackground(Ui.glass((int) (34 * S), Palette.card(), Palette.CARD_BD));
        navIcon = new ImageView(c);
        navIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        navIcon.setImageResource(IconAssets.hero(9));
        navIconBox.addView(navIcon, Ui.flGravity((int) (84 * S), (int) (84 * S), Gravity.CENTER));
        nav.addView(navIconBox, Ui.lpm((int) (128 * S), (int) (128 * S), 0, 0, 0,
                (int) (26 * S), 0));

        LinearLayout navTxt = Ui.col(c);
        navTxt.setGravity(Gravity.CENTER_VERTICAL);
        navAct = Ui.shadowText(c, "未在导航", TS_NAV_ACT, Palette.TX, true);
        navAct.setSingleLine(true);
        navAct.setEllipsize(android.text.TextUtils.TruncateAt.END);
        navTxt.addView(navAct);
        navDist = Ui.shadowText(c, "点击进入导航", TS_NAV_DIST, Palette.TX, false);
        navDist.setAlpha(0.7f);
        navDist.setSingleLine(true);
        navDist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        navTxt.addView(navDist, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (8 * S), 0, 0, 0));
        navRemain = Ui.shadowText(c, "", TS_NAV_DIST, Palette.TX, false);
        navRemain.setAlpha(0.7f);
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
        addView(nav, Ui.flpm(NAV_W, NAV_H, Gravity.TOP | Gravity.START, NAV_X, NAV_Y, 0, 0));
        navStrip = nav;

        /* ---- 第二行：电子眼/巡航信息卡（参考桌面: 居中 y216，红边圆角卡）---- */
        infoCard = Ui.shadowText(c, "", TS_INFO, Palette.TX, true);
        infoCard.setBackground(Ui.glass((int) (18 * S), 0x59FF3B30, Palette.RED));
        infoCard.setPadding((int) (30 * S), (int) (12 * S), (int) (30 * S), (int) (12 * S));
        infoCard.setVisibility(GONE);
        addView(infoCard, Ui.flpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL,
                0, ROW2_Y, 0, 0));

        /* ---- 第二行左：车道卡（参考桌面: x40 y216 w480，车道行 + 路况条 + 提示）---- */
        laneBox = Ui.col(c);
        laneBox.setGravity(Gravity.CENTER_HORIZONTAL);
        laneBox.setBackground(Ui.glass((int) (20 * S), Palette.card(), Palette.CARD_BD));
        laneBox.setPadding((int) (24 * S), (int) (14 * S), (int) (24 * S), (int) (16 * S));
        laneBox.setVisibility(GONE);

        laneRow = Ui.row(c);
        laneRow.setGravity(Gravity.CENTER_VERTICAL);
        laneBox.addView(laneRow, Ui.lpm(LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (120 * S), 0, (int) (10 * S), 0, 0, 0));

        tmcBar = new TmcBarView(c);
        laneBox.addView(tmcBar, Ui.lpm(LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (44 * S), 0, (int) (10 * S), 0, 0, 0));

        laneTip = Ui.text(c, "", TS_LANE_TIP, Palette.TX, true);
        laneTip.setAlpha(0.75f);
        laneBox.addView(laneTip, Ui.lpm(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, (int) (6 * S), 0, 0, 0));

        addView(laneBox, Ui.flpm(LANE_W, LinearLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START, LEFT_X, ROW2_Y, 0, 0));
    }

    public void setListener(Listener l) {
        listener = l;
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
        if (!userEnabled) return;          // 用户关掉了这一页的导航信息
        DataHub.Guide g = hub.guide;
        boolean navigating = hub.navigating();

        /* ---- 导航条：可见性 / 陈旧淡化，由状态机决定 ---- */
        int vis = navVisibility(hub, g);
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
            Ui.setText(navRemain, rt);
            navRemain.setVisibility(navigating && rt.length() > 0 ? VISIBLE : GONE);
        }

        /* ---- 以下四项与导航条无关：无论导航条显不显示，每帧都要跑 ---- */
        setInfoCard(cameraTip(hub));
        updateLanes(hub);
        updateLamp(hub);
        updateTmc(hub, navigating);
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

    /** 设置页开关：整块导航区（导航条 + 红绿灯 + 车道 + 路况 + 电子眼）是否显示。 */
    public void setUserEnabled(boolean on) {
        userEnabled = on;
        if (!on) hideAll();
    }

    /** 关闭时把所有子块收掉（否则会停在最后一次可见的状态）。 */
    private void hideAll() {
        navStrip.setVisibility(GONE);
        lamp.setVisibility(GONE);
        lamp.hide();
        infoCard.setVisibility(GONE);
        laneBox.setVisibility(GONE);
        tmcBar.hide();
        tmcBar.setVisibility(GONE);
        lastLaneCount = -1;
        lastTmcHash = Integer.MIN_VALUE;
        navState = ST_IDLE;
        stoppedSince = 0;
    }

    /** v2.5.0：壁纸上半屏偏亮时，导航条大字切成深色（否则白字糊在浅色壁纸上）。 */
    private boolean textLight;

    public void setTextLight(boolean light) {
        if (light == textLight) return;
        textLight = light;
        applyTextTint();
    }

    private void applyTextTint() {
        int c = textLight ? 0xFF1B2430 : Palette.TX;
        navAct.setTextColor(c);
        navDist.setTextColor(c);
        navRemain.setTextColor(c);
        float r = textLight ? 2.5f : Palette.SHADOW_R;
        float dy = textLight ? 1f : Palette.SHADOW_DY;
        int sc = textLight ? 0x70FFFFFF : Palette.SHADOW_COLOR;
        navAct.setShadowLayer(r, 0f, dy, sc);
        navDist.setShadowLayer(r, 0f, dy, sc);
        navRemain.setShadowLayer(r, 0f, dy, sc);
        /* 转向图标不动：它外面有深色玻璃圆角底（navIconBox），任何壁纸上都有衬底。 */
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

    private static String n(String s) {
        return s == null ? "" : s;
    }

    private void updateLanes(DataHub hub) {
        DataHub.Lane[] lanes = hub.lanes;
        boolean laneLive = hub.laneVisible();
        if (!laneLive) {
            laneBox.setVisibility(GONE);
            lastLaneCount = -1;
            return;
        }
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
                iv.setImageResource(IconAssets.lane(lanes[i].backIcon));
                boolean adv = lanes[i].advised;
                iv.setColorFilter(adv ? Palette.laneAdvColor() : Palette.laneColor(),
                        android.graphics.PorterDuff.Mode.SRC_IN);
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

    private void updateLamp(DataHub hub) {
        DataHub.TrafficLight tl = hub.tl;
        if (!hub.tlVisible()) {
            lamp.setVisibility(GONE);
            lamp.hide();
            return;
        }
        lamp.setVisibility(VISIBLE);
        lamp.setLamp(tl.status == 1, tl.leftNow());
    }

    private void updateTmc(DataHub hub, boolean navigating) {
        DataHub.Tmc t = hub.tmc;
        if (!navigating || !t.fresh() || !t.enabled || t.segs == null || t.segs.length == 0) {
            tmcBar.hide();
            tmcBar.setVisibility(GONE);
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
            lastTmcHash = Integer.MIN_VALUE;
            return;
        }
        tmcBar.setVisibility(VISIBLE);
        tmcBar.setSegments(st, ra, tmcTip(worst, t.residualDis));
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
        if (!g.cameraFresh() && g.curSpeed < 0) return "";
        StringBuilder sb = new StringBuilder();
        if (g.curSpeed >= 0) sb.append("车速 ").append(g.curSpeed);
        if (g.cameraFresh()) {
            if (sb.length() > 0) sb.append(" · ");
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
