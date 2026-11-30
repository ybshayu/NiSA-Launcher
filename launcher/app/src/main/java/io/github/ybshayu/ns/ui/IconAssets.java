package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

/**
 * 位图资源表：转向箭头 + 车道箭头（v1.7.3，与 参考桌面 的 NavIcons 同一方案）。
 *
 * <p><b>转向箭头</b>：用 `hud_sou1..hud_sou28` 位图（参考桌面桌面那套白色 140×140 线性图标），
 * 按高德的 ICON 值一一对应（ICON K → hud_souK）。参考桌面用实车验证过这张表
 * （v2.5.1 视觉复核 8/8 对得上：2=左转…9=直行、15=终点旗），比自己画 SVG 可靠。
 *
 * <p><b>车道箭头</b>：`land_0..land_83`，与 `drive_way_lane_Back_icon` 1:1。
 * 关键点（参考桌面 v3.5.6 的结论）：**图标自带的颜色在壁纸上几乎看不见**，
 * 所以要用 SRC_IN 染色——普通车道染亮白、推荐车道染参考桌面红；形状和抗锯齿不受影响。
 * 注意**不要再叠 alpha**，否则普通车道会灰蒙蒙的（参考桌面只靠颜色区分）。
 */
public final class IconAssets {

    private IconAssets() {
    }

    /* ---------- 转向箭头（高德 ICON → hud_souK，恒等映射） ---------- */

    private static final int[] HERO = new int[29];

    static {
        for (int i = 0; i < HERO.length; i++) HERO[i] = hudId(i == 0 ? 9 : i);
    }

    private static int hudId(int k) {
        try {
            return io.github.ybshayu.ns.R.drawable.class.getField("hud_sou" + k).getInt(null);
        } catch (Throwable t) {
            try {
                return io.github.ybshayu.ns.R.drawable.hud_sou9;
            } catch (Throwable t2) {
                return 0;
            }
        }
    }

    /** 高德 ICON → 转向箭头位图（越界回落直行）。 */
    public static int hero(int icon) {
        /* v1.9.15：实车日志证明 ICON=8 = 直行，而 hud_sou8 是掉头 → 用 hud_sou9。
         * 证据见 IconPaths.turnText 的同名注释。 */
        if (icon == 8) icon = 9;
        if (icon >= 1 && icon < HERO.length) return HERO[icon];
        return HERO[9];
    }

    /* ---------- 车道箭头（drive_way_lane_Back_icon → land_N，恒等） ---------- */

    private static final int[] LANE = new int[84];

    static {
        for (int i = 0; i < LANE.length; i++) LANE[i] = landId(i);
    }

    private static int landId(int i) {
        try {
            return io.github.ybshayu.ns.R.drawable.class.getField("land_" + i).getInt(null);
        } catch (Throwable t) {
            return io.github.ybshayu.ns.R.drawable.land_0;
        }
    }

    /** backIcon 超出范围时回落直行。 */
    public static int lane(int backIcon) {
        if (backIcon >= 0 && backIcon < LANE.length) return LANE[backIcon];
        return LANE[0];
    }

    /* ---------- 环岛出口图标（参考桌面 hud_dn / hud_ds，v1.9.11） ----------
     * 参考桌面 manage/s/c.java 的映射：turnType 11/12 → hud_dn[出口-1]（逆时针环岛），
     * 17/18 → hud_ds[出口-1]（顺时针）；图标里自带"第 N 出口"的数字。
     * 出口号来自高德 10001 的 ROUNG_ABOUT_NUM（参考桌面同样读这个字段）。 */

    /**
     * 环岛出口图已改 RoundaboutPainter 绘制（三页同源）；
     * 本方法保留签名返回 0，调用方据此走绘制分支。
     */
    public static int roundabout(int turnType, int num) {
        return 0;
    }

    private static int id(String name) {
        try {
            return io.github.ybshayu.ns.R.drawable.class.getField(name).getInt(null);
        } catch (Throwable t) {
            return 0;
        }
    }

    /* ---------- 推荐车道样式识别（参考桌面 v3.5.6/v3.5.7 同款） ----------
     * 参考桌面那套 land 图标把状态画进了图里：红色系=推荐样式，深蓝灰=普通。
     * 这里在**后台线程**扫一遍（每张 <1KB），扫完前一律返回 false（先按普通色渲染）。
     * 参考桌面踩过的坑：在主线程懒加载扫描会让车机卡 8~10 秒并触发看门狗，所以必须预热。 */

    private static boolean[] recStyle;
    private static volatile boolean recStyleReady;

    /** 启动时调一次（后台线程扫描，完成后回调主线程）。 */
    public static void warmUp(final Context c, final Runnable onDone) {
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                ensureClassified(app);
                if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone);
            }
        }, "icons-warmup").start();
    }

    public static boolean isClassified() {
        return recStyleReady;
    }

    /** 这张图本身是不是参考桌面的"推荐"红样式；扫描没完成前返回 false。 */
    public static boolean isRecommendedStyle(int backIcon) {
        if (!recStyleReady) return false;
        return backIcon >= 0 && backIcon < LANE.length && recStyle[backIcon];
    }

    private static synchronized void ensureClassified(Context c) {
        if (recStyleReady) return;
        boolean[] out = new boolean[LANE.length];
        for (int i = 0; i < LANE.length; i++) {
            try {
                Bitmap b = BitmapFactory.decodeResource(c.getResources(), LANE[i]);
                if (b != null) {
                    out[i] = redDominant(b);
                    b.recycle();
                }
            } catch (Throwable ignored) {
            }
        }
        recStyle = out;
        recStyleReady = true;
    }

    private static boolean redDominant(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int step = Math.max(1, Math.min(w, h) / 24);
        int red = 0, opaque = 0;
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int px = bmp.getPixel(x, y);
                if ((px >>> 24) < 128) continue;
                opaque++;
                int r = (px >> 16) & 0xFF, g = (px >> 8) & 0xFF, bl = px & 0xFF;
                if (r > 120 && r > g * 3 / 2 && r > bl * 3 / 2) red++;
            }
        }
        return opaque > 0 && red * 10 >= opaque * 4;
    }
}
