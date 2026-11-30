package io.github.ybshayu.ns.data;

import io.github.ybshayu.ns.HsaeService;

/**
 * v2.1.5：系统自检的静态清单。
 *
 * <p>只描述「桌面依赖哪些车机服务」，<b>不持有任何连接</b>——连接状态由
 * {@link DataHub#healthSnapshot()} 现场探一次再填，避免两处各自维护一份状态、
 * 时间一长就对不上。
 *
 * <p>设置页「系统自检」和 DataHub 的看门狗共用这同一份清单：
 * 看门狗每 30 秒按它巡检并重连，界面点开时按它现场探一次。
 */
public final class Health {

    public static final class Item {
        public final String label;
        public final String service;
        /** 核心项：挂了直接影响开车时最常用的功能，界面用红色标出来。 */
        public final boolean core;
        /** 服务在 ServiceManager 里、且 ping 得通（现场探测结果）。 */
        public boolean up;
        /** 桌面自己是否持有连接（现场探测结果）。 */
        public boolean bound;

        Item(String label, String service, boolean core) {
            this.label = label;
            this.service = service;
            this.core = core;
        }

        /** 正常 = 服务在、且我们连上了。 */
        public boolean ok() {
            return up && bound;
        }

        /** 一行给人看的结论，设置页直接显示。 */
        public String stateText() {
            if (!up) return "服务缺失";
            if (!bound) return "未连接";
            return "正常";
        }
    }

    public static final Item VEHICLE = new Item("车辆信息", HsaeService.VEHICLE, true);
    public static final Item AIR = new Item("空调", HsaeService.AIR, false);
    public static final Item DIAGNOSE = new Item("诊断", HsaeService.DIAGNOSE, true);
    public static final Item SETTINGS = new Item("设置", HsaeService.SETTINGS, false);
    public static final Item BT = new Item("蓝牙音乐", HsaeService.BT_MUSIC_MANAGER, true);

    /** 巡检顺序 = 界面显示顺序。 */
    /* v2.5.7：HMI（方控按键）一项随方控一起移除。 */
    public static final Item[] BINDERS = {VEHICLE, AIR, DIAGNOSE, SETTINGS, BT};

    private Health() {
    }
}
