package io.github.ybshayu.ns.data;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * v2.3.4：**只在启动参数带 {@code --ez demo true} 时**才跑的演示数据注入器。
 *
 * <p>用途：手机上没有车机信号（高德广播 / 车道 / 红绿灯 / AVRCP 音乐），
 * 主页改版后没法在手机上验证「导航中」和「有音乐」的样子。这里把一整套数据
 * 每秒灌一遍，让界面进入"全功能状态"以便截图核对。
 *
 * <p><b>安全边界</b>（用户明确要求过不能污染实车数据）：
 * <ul>
 *   <li>只由 {@code HomeActivity} 读取 Intent extra 显式触发，
 *       <b>车机正常开机不带这个 extra，永远走不到这里</b>；</li>
 *   <li>只写内存里的 {@link DataHub}，不落任何持久化配置；</li>
 *   <li>进程一退出就结束（Handler 随进程消失），下次正常启动即恢复真实数据；</li>
 *   <li>真实广播到达时会覆盖演示值 —— 演示不抢权。</li>
 * </ul>
 *
 * <p>触发方式：
 * <pre>
 * adb shell am start -n io.github.ybshayu.ns/.HomeActivity --ez demo true
 * </pre>
 */
public final class DemoInject {

    /** 歌词轮换：短句 → 长句 → 极短句，用来验证「字号自适应且整行完整」。 */
    private static final String[] LYRICS = {
            "如果那两个字没有颤抖",
            "如果那两个字没有颤抖我不会发现我难受",
            "怎么说出口",
            "也不过是分手",
    };

    private static Handler handler;
    private static long t0;
    private static int lastLyric = -1;
    /** v2.4.1：>0 表示到点后停止灌内容、只保持车速 —— 用来验证「断流但车在跑」导航条不消失。 */
    private static long stopAtMs = -1;
    /** v2.4.2：>0 表示到点后模拟「车停下」（车速归零），用来验证停车退出。 */
    private static long parkAtMs = -1;
    /** v1.0.6：巡航演示 —— 只灌 60021 路名，不灌目的地/引导/车道/路况。 */
    private static boolean cruise;

    private DemoInject() {
    }

    public static void start(final DataHub hub) {
        start(hub, 0, 0);
    }

    /**
     * @param stopSecAfter 多少秒后停止注入内容（只继续模拟车辆行驶），0 = 一直注入
     */
    public static void start(final DataHub hub, final int stopSecAfter) {
        start(hub, stopSecAfter, 0);
    }

    /**
     * @param stopSecAfter 多少秒后停止注入导航内容（继续模拟行驶），0 = 一直注入
     * @param parkSecAfter 多少秒后模拟停车（车速归零），0 = 不停车
     */
    public static void start(final DataHub hub, final int stopSecAfter, final int parkSecAfter) {
        start(hub, stopSecAfter, parkSecAfter, false);
    }

    /**
     * @param stopSecAfter 多少秒后停止注入导航内容（继续模拟行驶），0 = 一直注入
     * @param parkSecAfter 多少秒后模拟停车（车速归零），0 = 不停车
     * @param cruiseOnly   true = 巡航演示（无目的地：只有 60021 路名 + 红绿灯）
     */
    public static void start(final DataHub hub, final int stopSecAfter, final int parkSecAfter,
                             final boolean cruiseOnly) {
        if (handler != null) return;
        t0 = SystemClock.elapsedRealtime();
        stopAtMs = stopSecAfter > 0 ? stopSecAfter * 1000L : -1;
        parkAtMs = parkSecAfter > 0 ? parkSecAfter * 1000L : -1;
        cruise = cruiseOnly;
        handler = new Handler(Looper.getMainLooper());
        handler.post(new Runnable() {
            public void run() {
                try {
                    tick(hub);
                } catch (Throwable ignored) {
                    // 演示通道绝不允许把正式进程带崩
                }
                handler.postDelayed(this, 1000);
            }
        });
    }

    private static void tick(DataHub hub) {
        long el = SystemClock.elapsedRealtime() - t0;
        long now = SystemClock.elapsedRealtime();

        /* v2.4.2：到点后模拟停车（车速 0）—— 用来验证「停车 10 秒导航条才退出」。 */
        if (parkAtMs > 0 && el > parkAtMs) {
            hub.car.speed = 0;
            hub.car.acc = true;
            hub.car.updatedMs = now;
            return;
        }
        /* v2.4.1：到点后模拟「高德广播断流、但车还在开」—— 只写车辆通道，不再灌任何导航内容。 */
        if (stopAtMs > 0 && el > stopAtMs) {
            hub.car.speed = 45;
            hub.car.acc = true;
            hub.car.updatedMs = now;
            return;
        }
        /* 演示期间也把车辆通道撑起来，否则 accOff / moving 判据拿不到数据。 */
        hub.car.speed = 45;
        hub.car.acc = true;
        hub.car.updatedMs = now;

        /* v1.0.6：巡航演示 —— 只有 60021 路名（高德开着但没设目的地）。
         * 不灌 updateGuide / lanes / tmc，界面就该是巡航态：导航条「路名 + 巡航中」，
         * 车道行与路况条都不出现。 */
        if (cruise) {
            hub.updateCruiseRoad("人民中路");
            int lft = 32 - (int) ((el / 1000) % 32);
            hub.updateTrafficLight(1, lft, 0, 2, 0);
            return;
        }

        /* ---- 1. 导航引导：右转进春熙路，前方 500m ---- */
        hub.updateGuide(
                "人民中路",            // curRoad
                "春熙路",              // nextRoad
                "总府路",              // nextNextRoad
                3,                     // icon（3 = 右转）
                3,                     // newIcon
                -1,                    // nextNextIcon
                500,                   // segRemainDis
                40,                    // segRemainTime（秒）
                8600,                  // routeRemainDis
                720,                   // routeRemainTime（秒）
                60,                    // limitedSpeed
                200,                   // cameraDist
                1015,                  // cameraType（1015 = 测速）
                60,                    // cameraSpeed
                45,                    // curSpeed
                90,                    // direction
                8600,                  // routeAllDis
                720,                   // routeAllTime
                0);                    // roundaboutNum

        /* ---- 2. 车道：三条，中间车道推荐（先 guide 后 lanes，laneNextRoad 才匹配）---- */
        DataHub.Lane[] lanes = new DataHub.Lane[3];
        int[] icons = {10, 11, 12};
        for (int i = 0; i < 3; i++) {
            lanes[i] = new DataHub.Lane();
            lanes[i].number = i + 1;
            lanes[i].backIcon = icons[i];
            lanes[i].advised = i == 1;
            lanes[i].updatedMs = now;
        }
        hub.updateLanes(lanes);

        /* ---- 3. 红绿灯：红灯，32 秒倒计时循环 ---- */
        int left = 32 - (int) ((el / 1000) % 32);
        hub.updateTrafficLight(1, left, 0, 2, 0);

        /* ---- 4. 路况：畅通 / 缓行 / 拥堵 三段 ---- */
        DataHub.TmcSeg[] segs = new DataHub.TmcSeg[3];
        int[] st = {1, 2, 3};
        int[] pct = {50, 30, 20};
        for (int i = 0; i < 3; i++) {
            segs[i] = new DataHub.TmcSeg();
            segs[i].number = i + 1;
            segs[i].percent = pct[i];
            segs[i].distance = 8600 * pct[i] / 100;
            segs[i].status = st[i];
        }
        hub.updateTmc(true, 0, 8600, 8600, segs);

        /* ---- 5. 音乐：十年 / 陈奕迅，206 秒，播放中，歌词每 3 秒轮换一句 ---- */
        hub.updateTrack("十年", "陈奕迅", "黑白灰", 206000L);
        hub.updatePlayStatus(true);
        hub.updateProgress(20000L + (el / 1000) * 1000L, 206000L);

        int idx = (int) ((el / 3000) % LYRICS.length);
        if (idx != lastLyric) {
            lastLyric = idx;
            hub.updateLyricLine(LYRICS[idx]);
        }
    }
}
