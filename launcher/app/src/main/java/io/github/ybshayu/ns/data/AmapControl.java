package io.github.ybshayu.ns.data;

import android.content.Context;
import android.content.Intent;

/**
 * 高德车机版控制指令（标准广播协议）。
 *
 * <p><b>退出导航 = KEY_TYPE 10010</b>。这不是猜的：
 * <ul>
 *   <li>参考桌面桌面 {@code manage/s/i/g.java} 的退出按钮最终发 {@code f.a(10010, null)}，
 *       其广播目标是 {@code com.autonavi.amapauto.adapter.internal.AmapAutoBroadcastReceiver}，
 *       action {@code AUTONAVI_STANDARD_BROADCAST_RECV}，额外字段 {@code KEY_TYPE}，
 *       flags = 32（FLAG_INCLUDE_STOPPED_PACKAGES）。</li>
 *   <li>高德 9.1.0.600087 的接收器把 10010 映射到高德内部类 s00
 *       （类名 {@code StopGuideAction}），执行 {@code nativeStopGuide()}——
 *       即"停止引导/退出导航"。证据来自对设备同版本 APK 的反编译。</li>
 * </ul>
 *
 * <p>只发广播，不 force-stop 高德：后者会把整个应用杀掉，用户下次打开要重新冷启动，
 * 而且会丢失"最近目的地"等界面状态；10010 是官方协议里的正常退出。
 */
public final class AmapControl {

    /** 高德车机版包名（可在设置里换，这里与 Apps.ALL 保持一致）。 */
    public static final String PKG = "com.autonavi.amapauto";
    private static final String RECEIVER =
            "com.autonavi.amapauto.adapter.internal.AmapAutoBroadcastReceiver";
    private static final String ACTION_RECV = "AUTONAVI_STANDARD_BROADCAST_RECV";

    private AmapControl() {
    }

    /** 让高德结束当前导航（对应参考桌面导航卡的 X）。 */
    public static void exitNavigation(Context c) {
        send(c, 10010, null, null, null);
    }

    /**
     * 回家 / 去公司：发起导航。
     *
     * <p>序列照抄参考桌面 {@code manage/s/i/g.java} 的 r()/s()：
     * <pre>
     *   10045 EXTRA_TYPE=1(家)/2(公司)   → 取高德保存的地址（GetHomeOrCopInfoAction）
     *   10040 DEST=0(家)/1(公司), IS_START_NAVI=0 → HomeOrCompanyNaviAction 发起导航
     * </pre>
     * 10040 的 DEST 与 10045 的 EXTRA_TYPE 是两套编号，别混。
     *
     * <p><b>v2.1.3：去掉 10031（GoBackground）。</b>用户要求“点回家/公司就拉起
     * 高德车机版并在里面开始回家/公司导航”，人要留在高德里看导航，不再退回桌面。
     * 拉起高德由 HomeActivity 先 openApp、再延迟发本指令（高德的协议接收器是
     * 运行时动态注册的，冷启动头一秒广播会丢，先拉起再发最稳）。
     */
    public static void startHomeNavigation(Context c) {
        send(c, 10045, "EXTRA_TYPE", 1, null);
        send(c, 10040, "DEST", 0, "IS_START_NAVI");
    }

    public static void startCompanyNavigation(Context c) {
        send(c, 10045, "EXTRA_TYPE", 2, null);
        send(c, 10040, "DEST", 1, "IS_START_NAVI");
    }

    /**
     * v1.9.30：单独把高德压回后台。
     *
     * <p>10040 会启动高德的导航 Activity；实车验证时立即发的 10031 往往在 Activity
     * 真正起来之前就被处理了，所以用户会看到“切到高德停一下再回来”。在 10040 之后
     * 再补发一次/两次延迟的 10031，可以把它压回后台。只影响前后台，不停止导航。
     */
    public static void goBackground(Context c) {
        send(c, 10031, null, null, null);
    }

    /**
     * @param key      KEY_TYPE
     * @param intKey   可选的 int extra 名（如 EXTRA_TYPE / DEST）
     * @param intValue 该 extra 的值
     * @param flagKey  可选再带一个 0 值 int extra（IS_START_NAVI 固定 0）
     */
    private static void send(Context c, int key, String intKey, Integer intValue, String flagKey) {
        if (c == null) return;
        Intent i = new Intent();
        i.setPackage(PKG);
        i.setClassName(PKG, RECEIVER);
        i.setAction(ACTION_RECV);
        i.putExtra("KEY_TYPE", key);
        if (intKey != null && intValue != null) i.putExtra(intKey, intValue.intValue());
        if (flagKey != null) i.putExtra(flagKey, 0);
        i.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);   // 与参考桌面的 setFlags(32) 一致
        try {
            c.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }
}
