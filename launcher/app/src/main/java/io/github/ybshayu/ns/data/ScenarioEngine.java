package io.github.ybshayu.ns.data;

import android.os.SystemClock;

import java.util.Calendar;

/**
 * 场景助手引擎（v1.7.7）。
 *
 * <p>原来这个页面只有开关、什么都不执行，而且描述里写的"手刹""来电状态"本车根本拿不到
 * （实车结论：诊断通道的门/手刹原始值语义未验证，蓝牙电话通道也没有接）。
 * 这一版**只做本车真的能做的六件事**，全部基于已验证的数据源：
 *
 * <table>
 *   <tr><th>#</th><th>场景</th><th>触发（数据源）</th><th>动作</th></tr>
 *   <tr><td>0</td><td>上车问候</td><td>ACC 上升沿（AccStateReceiver / car.acc）</td><td>按时段问候</td></tr>
 *   <tr><td>1</td><td>下班回家</td><td>工作日 17:00–20:00 的 ACC ON</td><td>只提示，不自动打开高德</td></tr>
 *   <tr><td>2</td><td>夜间自动</td><td>车灯字节（诊断通道，0/1 已验证）</td><td>切夜间主题（关掉则只按时段）</td></tr>
 *   <tr><td>3</td><td>停车暂停音乐</td><td>P 挡 + 静止 60 秒</td><td>暂停蓝牙音乐</td></tr>
 *   <tr><td>4</td><td>蓝牙连接提示</td><td>手机连接上升沿（A2DP/BTM）</td><td>提示设备名</td></tr>
 *   <tr><td>5</td><td>超速提醒</td><td>高德 LIMITED_SPEED + CUR_SPEED</td><td>桌面四边红色闪烁（60 秒最多一次，无文字）</td></tr>
 * </table>
 *
 * <p>由 HomeActivity 的每秒 tick 驱动（{@link #onTick}），不需要额外线程。
 * "每程一次"类的场景用 ACC 周期做边界，ACC 关掉时重置。
 */
public final class ScenarioEngine {

    /** UI 侧要执行的动作（弹提示 / 打开高德 / 暂停音乐）。 */
    public interface Ui {
        void toast(String msg);
        /** 居中大字提示（问候/重要提醒用）。 */
        void toastBig(String msg);
        void openAmap();
        void pauseMusic();
        /** v2.1.1：超速提醒——桌面四边红色光带闪烁（替代文字）。 */
        void flashOverspeed();
        void log(String msg);
    }

    public static final int SCN_WELCOME = 0;
    public static final int SCN_GO_HOME = 1;
    public static final int SCN_NIGHT = 2;
    public static final int SCN_PARK_PAUSE = 3;
    public static final int SCN_BT_ALERT = 4;
    public static final int SCN_OVERSPEED = 5;
    public static final int COUNT = 6;

    private static final long PARK_PAUSE_MS = 60 * 1000L;    // 静止多久才暂停音乐
    private static final long OVERSPEED_GAP_MS = 60 * 1000L; // 超速提示最短间隔
    /**
     * v2.1.8：上车问候的最短间隔。
     *
     * <p>2026-10-28 实车日志：13:46–13:50 四分钟内问候了 4 次「中午好」。
     * ACC 状态来自诊断字节/轮询（不是广播），上下电抖动或短时开关都会产生新的上升沿，
     * 而「每程一次」的 welcomed 标记只在连续 5 秒 ACC=false 后才复位，压不住这种节奏。
     * 加一道时间闸：10 分钟内只问候一次。
     */
    private static final long WELCOME_GAP_MS = 10 * 60 * 1000L;

    private final Prefs prefs;
    private final Ui ui;

    /* 每程一次的状态（ACC 关闭时复位） */
    private boolean accWasOn;
    private boolean welcomed;
    private boolean wentHome;
    /** v2.1.8：上次上车问候的时刻（elapsedRealtime）。初值取负的间隔，保证首次必定问候。 */
    private long lastWelcomeMs = -WELCOME_GAP_MS;
    private long parkSinceMs;
    private boolean parkedPaused;
    private boolean btWasConnected;
    private long lastOverspeedMs;
    /** ACC 首次变 false 的时刻；要连续 5 秒才认定"真的熄火"（v1.9.15）。 */
    private long accOffSince;

    public ScenarioEngine(Prefs p, Ui u) {
        prefs = p;
        ui = u;
    }

    private boolean on(int idx) {
        return prefs.getScenario(idx);
    }

    /** 每秒调一次（HomeActivity 的 tick）。 */
    public void onTick(DataHub hub) {
        DataHub.Car c = hub.car;

        /* ACC 周期：关掉时复位"每程一次"的标记。
         * v1.9.15：加 5 秒去抖——实车日志里 ACC 曾每秒抖动（回调 false / 轮询 true），
         * 原来每一拍 false 都会把 welcomed 复位，导致"上车问候"刷了 60 次。
         * 现在必须连续 5 秒 ACC=false 才认为这一程结束。 */
        if (!c.acc) {
            long now = SystemClock.elapsedRealtime();
            if (accOffSince == 0) accOffSince = now;
            if (now - accOffSince >= 5000) {
                accWasOn = false;
                welcomed = false;
                wentHome = false;
                parkSinceMs = 0;
                parkedPaused = false;
            }
            return;
        }
        accOffSince = 0;
        boolean accEdge = !accWasOn;
        accWasOn = true;

        /* 0 上车问候：ACC 上升沿，按时段问候（v2.1.8：10 分钟内只问一次） */
        if (on(SCN_WELCOME) && accEdge && !welcomed) {
            welcomed = true;
            long nowW = SystemClock.elapsedRealtime();
            if (nowW - lastWelcomeMs < WELCOME_GAP_MS) {
                ui.log("SCN 上车问候 → 跳过（10 分钟内已问候过）");
            } else {
                lastWelcomeMs = nowW;
                int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                String hi = h < 6 ? "凌晨好" : h < 11 ? "早上好" : h < 14 ? "中午好"
                        : h < 18 ? "下午好" : "晚上好";
                ui.toastBig(hi + "，欢迎上车");
                ui.log("SCN 上车问候 → " + hi);
            }
        }

        /* 1 下班回家：工作日 17:00–20:00 的 ACC ON，只提示，不自动打开高德。
         * v2.1.0：实车反馈开机后高德被自动拉起，用户必须按 Home 才回到桌面；
         * 这里不再调用 openAmap()，是否导航由用户自己点“回家”。 */
        if (on(SCN_GO_HOME) && accEdge && !wentHome) {
            Calendar now = Calendar.getInstance();
            int dow = now.get(Calendar.DAY_OF_WEEK);
            boolean weekday = dow != Calendar.SATURDAY && dow != Calendar.SUNDAY;
            int h = now.get(Calendar.HOUR_OF_DAY);
            if (weekday && h >= 17 && h < 20) {
                wentHome = true;
                ui.toast("下班时间，需要导航请点「回家」");
                ui.log("SCN 下班回家 → 提示（不自动打开高德）");
            }
        }

        /* 3 停车暂停音乐：P 挡 + 静止 60 秒 */
        boolean parked = c.parkState == 1 || (c.speed == 0 && c.acc && !hub.guide.fresh());
        if (on(SCN_PARK_PAUSE) && parked && hub.music.playing) {
            long now = SystemClock.elapsedRealtime();
            if (parkSinceMs == 0) parkSinceMs = now;
            else if (!parkedPaused && now - parkSinceMs >= PARK_PAUSE_MS) {
                parkedPaused = true;
                ui.pauseMusic();
                ui.toast("停车超过 1 分钟，音乐已暂停");
                ui.log("SCN 停车暂停音乐");
            }
        } else if (!parked) {
            parkSinceMs = 0;
            parkedPaused = false;
        }

        /* 4 蓝牙连接提示：连接上升沿 */
        boolean bt = hub.conn.phoneConnected || hub.isBtMusicConnected();
        if (on(SCN_BT_ALERT) && bt && !btWasConnected) {
            String name = hub.conn.phoneConnected && hub.conn.phoneName != null
                    && hub.conn.phoneName.length() > 0 ? hub.conn.phoneName : "手机";
            ui.toast(name + " 已连接");
            ui.log("SCN 蓝牙连接提示 → " + name);
        }
        btWasConnected = bt;

        /* 5 超速提醒：高德给了有效限速且当前车速超了（60 秒最多一次）。
         * v2.1.1：不再弹文字（实车反馈字小、一闪而过看不清），
         * 改为桌面四边红色光带闪烁，与高德超速一致。 */
        DataHub.Guide g = hub.guide;
        if (on(SCN_OVERSPEED) && g.fresh() && g.limitedSpeed > 0 && g.curSpeed > g.limitedSpeed) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastOverspeedMs > OVERSPEED_GAP_MS) {
                lastOverspeedMs = now;
                ui.flashOverspeed();
                ui.log("SCN 超速提醒 → 限速" + g.limitedSpeed + " 实际" + g.curSpeed
                        + "（边缘红光）");
            }
        }
    }
}
