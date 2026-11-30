package io.github.ybshayu.ns;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import io.github.ybshayu.ns.diag.FlightLog;

/**
 * 进程入口：拉起日志、记录启动次数、装崩溃兜底。
 * 桌面是 HOME 应用，进程基本常驻，这里做的事要尽量轻。
 */
public class LauncherApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        /* v1.7.8：整段恢复 参考桌面的防御式写法——**每步都包 try/catch**。
         * 这是 Application.onCreate，这里抛异常等于桌面根本起不来（车机就黑屏了），
         * 参考桌面在实车上验证过的写法是"任何一步失败都不许中断启动"。
         * 我移植时把它简化成了裸调用，属于把护栏拆了，退回 参考桌面的写法。 */
        FlightLog fl = null;
        try {
            fl = FlightLog.get(this);
        } catch (Throwable ignored) {
        }
        int runs = 0;
        try {
            SharedPreferences sp = getSharedPreferences("nisa_prefs", MODE_PRIVATE);
            runs = sp.getInt("processRunCount", 0) + 1;
            sp.edit().putInt("processRunCount", runs).apply();
        } catch (Throwable ignored) {
        }
        if (fl != null) {
            fl.log("APP", "进程启动 v" + versionName(this) + " (第 " + runs + " 次)");
        }

        /* 演示数据功能已移除（v1.2.0）：清掉旧版本留下的开关 */
        try {
            getSharedPreferences("nisa_prefs", MODE_PRIVATE).edit()
                    .remove("demoData").apply();
        } catch (Throwable ignored) {
        }

        installCrashHandler(fl);
    }

    /** 崩溃兜底（参考桌面的 installCrashHandler：装兜底本身也不许把启动带崩）。 */
    private static void installCrashHandler(final FlightLog fl) {
        try {
            final Thread.UncaughtExceptionHandler prev =
                    Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                public void uncaughtException(Thread t, Throwable e) {
                    try {
                        if (fl != null) fl.crash(t, e);
                    } catch (Throwable ignored) {
                    }
                    if (prev != null) prev.uncaughtException(t, e);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static String versionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }
}
