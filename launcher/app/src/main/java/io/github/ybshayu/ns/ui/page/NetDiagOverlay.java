package io.github.ybshayu.ns.ui.page;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.ybshayu.ns.diag.FlightLog;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URL;
import java.util.Collections;
import java.util.Enumeration;

/**
 * 网络诊断浮层（v1.6.1）。
 *
 * <p>为什么需要它：NTDA3这台车机的 TCU 是**定向流量**——只有白名单里的应用能上网
 * （已知高德地图、百度地图、车机自带天气能通，其它未知）。天气功能靠桌面自己发 HTTP，
 * 所以必须先搞清楚车机的拦截是**按应用**还是**按域名**：
 * <ul>
 *   <li>按域名拦 → 高德地图能通说明 {@code *.amap.com} 在白名单里，天气链路可能本来就能用；</li>
 *   <li>按应用拦 → 桌面的包名不在名单里，TCU 这条路发不出任何包，只能走 WiFi/热点。</li>
 * </ul>
 *
 * <p>诊断按"分层"来，每层单独给结论，这样一眼能看出断在哪：
 * 活动网络 → 本机 IP → DNS → TCP 443 → HTTP 各端点。
 * 结果同时写进飞行日志（日志开着的话），方便把车机日志拿回来。
 */
public class NetDiagOverlay extends FrameLayout {

    public interface Listener {
        void onClose();
        void onToast(String msg);
    }

    private static final int OK = 0, BAD = 1, INFO = 2;

    private static final int CONNECT_TIMEOUT = 5000;
    private static final int READ_TIMEOUT = 6000;
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 4.4.3; NisaLauncher) AppleWebKit/537.36";

    private final LinearLayout lines;
    private final ScrollView scroll;
    /** 本轮诊断的所有行（"落盘到日志"时整体写进飞行日志）。 */
    private final java.util.ArrayList<String> recorded = new java.util.ArrayList<String>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context ctx;
    private final FlightLog log;
    private Listener listener;
    private volatile boolean stopped;

    public NetDiagOverlay(Context c, final Listener l) {
        super(c);
        ctx = c.getApplicationContext();
        log = FlightLog.get(ctx);
        listener = l;

        setBackgroundColor(0xF2080B12);
        setPadding(30, 30, 30, 30 + Page.DOCK_SPACE);
        setClickable(true);

        LinearLayout col = Ui.col(c);
        addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(c, "网络诊断", 20, Palette.TX, true));
        TextView hint = Ui.text(c, "车机是定向流量，这页用来看哪一层被拦", 11, Palette.TX, false);
        hint.setAlpha(0.45f);
        head.addView(hint, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 12, 0, 0, 0));
        head.addView(Ui.spacer(c));

        TextView again = Ui.text(c, "重新诊断", 14, Palette.TX, true);
        again.setBackground(Ui.glass(13f, 0x3D4DA3FF, Palette.ACC));
        again.setPadding(20, 10, 20, 10);
        again.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                lines.removeAllViews();
                start();
            }
        });
        head.addView(again);

        /* 诊断结果除了上屏，还会写进飞行日志（NET 标签）。
         * 这里加一个"落盘"按钮：mark() 会立刻 flush + 镜像 U 盘，
         * 用户拔 U 盘就能把结果带走，不用拍照。 */
        TextView save = Ui.text(c, "落盘到日志", 14, Palette.TX, false);
        save.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        save.setPadding(18, 10, 18, 10);
        save.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                log.logForce("NET", "==== 诊断结果落盘（下面是最近一次诊断的全部行）====");
                for (int i = 0; i < recorded.size(); i++) {
                    log.logForce("NET", recorded.get(i));
                }
                log.mark("网络诊断结果已要求带出（U 盘 /sdcard/nisalog/）");
                if (listener != null) listener.onToast("已写入飞行日志，U 盘 /sdcard/nisalog/");            }
        });
        head.addView(save, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 12, 0, 0, 0));

        TextView close = Ui.text(c, "关闭", 14, Palette.TX, false);
        close.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        close.setPadding(18, 10, 18, 10);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                stopped = true;
                if (l != null) l.onClose();
            }
        });
        head.addView(close, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 12, 0, 0, 0));
        col.addView(head, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        lines = Ui.col(c);
        scroll.addView(lines, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(scroll, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 14, 0, 0));

        start();
    }

    /* ================= 跑诊断 ================= */

    private void start() {
        stopped = false;
        recorded.clear();
        new Thread(new Runnable() {
            public void run() {
                try {
                    run2();
                } catch (Throwable t) {
                    line("诊断中断：" + t, BAD);
                }
            }
        }, "netdiag").start();
    }

    private void run2() {
        line("—— 网络诊断 " + new java.text.SimpleDateFormat("MM-dd HH:mm:ss",
                java.util.Locale.US).format(new java.util.Date()) + " ——", INFO);

        /* 1. 系统认为有没有网 */
        NetworkInfo ni = null;
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            ni = cm.getActiveNetworkInfo();
        } catch (Throwable t) {
            line("读网络状态失败：" + t, BAD);
        }
        if (ni == null) {
            line("活动网络：无（系统层就没连上）", BAD);
        } else {
            line("活动网络：" + ni.getTypeName() + " / " + ni.getState()
                    + (ni.getExtraInfo() != null ? " / " + ni.getExtraInfo() : ""),
                    ni.isConnected() ? OK : BAD);
        }
        line("本机 IP：" + localIp(), INFO);

        /* 2. DNS */
        String amapIp = null;
        try {
            InetAddress a = InetAddress.getByName("www.amap.com");
            amapIp = a.getHostAddress();
            line("DNS www.amap.com → " + amapIp, OK);
        } catch (Throwable t) {
            line("DNS www.amap.com 失败：" + t.getClass().getSimpleName(), BAD);
        }
        try {
            InetAddress a = InetAddress.getByName("www.baidu.com");
            line("DNS www.baidu.com → " + a.getHostAddress(), OK);
        } catch (Throwable t) {
            line("DNS www.baidu.com 失败：" + t.getClass().getSimpleName(), BAD);
        }

        /* 3. TCP 直连（把 DNS/TCP 和 HTTP 分开，才知道是不是只挡应用层） */
        tcp("www.amap.com", 443);
        tcp("www.amap.com", 80);
        tcp("ip-api.com", 80);

        /* 4. HTTP 各端点 —— 天气链路要用到的全测一遍 */
        http("高德天气", "https://www.amap.com/service/weather?adcode=420100", 70);
        http("高德逆地理", "https://www.amap.com/service/regeo?longitude=114.31&latitude=30.59", 70);
        http("高德官方 restapi", "https://restapi.amap.com/v3/ip?key=probe", 70);
        http("IP 定位 ip-api", "http://ip-api.com/json/", 70);
        http("对照组 百度", "http://www.baidu.com", 50);

        line("—— 诊断结束 ——", INFO);
        line("把这一页拍照或抄下来即可判断拦截层级", INFO);
    }

    private void tcp(String host, int port) {
        Socket s = null;
        long t0 = System.currentTimeMillis();
        try {
            s = new Socket();
            s.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT);
            line("TCP " + host + ":" + port + " 通（"
                    + (System.currentTimeMillis() - t0) + "ms）", OK);
        } catch (Throwable t) {
            line("TCP " + host + ":" + port + " 不通：" + t.getClass().getSimpleName(), BAD);
        } finally {
            try {
                if (s != null) s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private void http(String name, String url, int bodyChars) {
        HttpURLConnection c = null;
        long t0 = System.currentTimeMillis();
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(CONNECT_TIMEOUT);
            c.setReadTimeout(READ_TIMEOUT);
            c.setRequestProperty("User-Agent", UA);
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String body = "";
            if (in != null) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) > 0 && bo.size() < 4096) bo.write(buf, 0, n);
                in.close();
                body = new String(bo.toByteArray(), "UTF-8").replaceAll("\\s+", " ");
                if (body.length() > bodyChars) body = body.substring(0, bodyChars) + "…";
            }
            line(name + " → HTTP " + code + "（" + (System.currentTimeMillis() - t0)
                    + "ms）" + (body.length() > 0 ? "\n    " + body : ""),
                    code == 200 ? OK : BAD);
        } catch (Throwable t) {
            line(name + " → 失败：" + t.getClass().getSimpleName()
                    + "（" + (System.currentTimeMillis() - t0) + "ms）", BAD);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** 取本机 IPv4（WiFi / 移动网络的地址，判断走的是哪条链路）。 */
    private String localIp() {
        try {
            StringBuilder sb = new StringBuilder();
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface ni : Collections.list(nis)) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    String ip = a.getHostAddress();
                    if (ip == null || ip.indexOf(':') >= 0) continue;   // 只看 IPv4
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(ni.getName()).append('=').append(ip);
                }
            }
            return sb.length() == 0 ? "无 IPv4 地址" : sb.toString();
        } catch (Throwable t) {
            return "读取失败：" + t;
        }
    }

    /* ================= 输出 ================= */

    private void line(final String text, final int kind) {
        recorded.add(text.replace('\n', ' '));
        log.log("NET", text.replace('\n', ' '));
        if (stopped) return;
        main.post(new Runnable() {
            public void run() {
                if (stopped || lines == null) return;
                TextView t = Ui.text(getContext(), text, 13,
                        kind == OK ? Palette.GRN : kind == BAD ? Palette.RED : Palette.TX, false);
                t.setLineSpacing(0, 1.4f);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(10f);
                bg.setColor(kind == OK ? 0x1A34C77B : kind == BAD ? 0x1AFF5D5D : 0x0FFFFFFF);
                t.setBackground(bg);
                t.setPadding(14, 9, 14, 9);
                lines.addView(t, Ui.lpm(LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
                scroll.post(new Runnable() {
                    public void run() {
                        scroll.fullScroll(View.FOCUS_DOWN);
                    }
                });
            }
        });
    }
}
