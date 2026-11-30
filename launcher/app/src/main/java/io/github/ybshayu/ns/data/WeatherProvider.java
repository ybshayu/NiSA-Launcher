package io.github.ybshayu.ns.data;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 天气（高德）。
 *
 * <p>数据源是**高德官网自己的天气服务**，2026-10-14 实测**不需要 key**：
 * <pre>
 * GET https://www.amap.com/service/weather?adcode=420100
 * {"status":"1","data":{"code":"1","result":"true","data":[
 *    {"report_time":"2026-10-14 19:20:00",
 *     "live":{"weather_name":"阴","weather_code":"02","temperature":"22"},
 *     "forecast_data":[{"wind_direction_desc":"东南风","wind_power_desc":"4-5",
 *                       "max_temp":"27","min_temp":"18","daynight":0}, ...]}]}}
 * </pre>
 *
 * <p>为什么要 adcode 而不是城市名：这个接口只认行政区划码（实测城市级 420100 与
 * 区级 420102 都能用，唯独"市辖区"码 110100 无效）。所以先用 GPS / IP 拿经纬度，
 * 再走高德的逆地理编码换 adcode：
 * <pre>
 * GET https://www.amap.com/service/regeo?longitude=114.31&amp;latitude=30.59
 * {"status":"1","data":{"city":"武汉市","cityadcode":"420100","provinceadcode":"420000",
 *                       "adcode":"420102", ...}}
 * </pre>
 * 直辖市（北京/上海/天津/重庆）的 cityadcode 是 110100 这种"市辖区"码，在天气接口里
 * 查不到，所以候选顺序是 cityadcode → 区级 adcode → provinceadcode，逐个试到有数据为止。
 *
 * <p>网络这一层**全部在后台线程**：车机 API 19 上任何一次主线程网络调用都是卡桌面的风险。
 * 定位失败 / 没网 / 接口挂了，就把快照标成不可用，UI 整段隐藏（车机上不留占位）。
 */
public final class WeatherProvider {

    /** 手动刷新的回执（主线程回调）。 */
    public interface Done {
        void onDone(boolean ok, String msg);
    }

    private static final String TAG = "Weather";

    private static final String URL_WEATHER = "https://www.amap.com/service/weather?adcode=";
    private static final String URL_REGEO = "https://www.amap.com/service/regeo?longitude=";
    private static final String URL_IP = "http://ip-api.com/json/?fields=status,lat,lon,city";

    /* 车机上这几个接口都是明文/普通 TLS，UA 用浏览器串最稳（有的网关按 UA 拦） */
    private static final String UA = "Mozilla/5.0 (Linux; Android 4.4.3; NisaLauncher) AppleWebKit/537.36";

    private static final int CONNECT_TIMEOUT = 8000;
    private static final int READ_TIMEOUT = 10000;

    /** 成功之后再隔多久重取。 */
    private static final long FRESH_MS = 30 * 60 * 1000L;
    /** 失败之后隔多久重试。 */
    private static final long RETRY_MS = 3 * 60 * 1000L;
    /** 超过这么久没成功，界面上就当作"没有天气"（宁可空着也不显示昨天的数据）。 */
    public static final long STALE_MS = 12 * 60 * 60 * 1000L;
    /** 轮询周期：只做"该不该刷新"的判断，不发请求。 */
    private static final long POLL_MS = 60 * 1000L;
    /** 定位结果多久算新鲜。 */
    private static final long LOC_FRESH_MS = 30 * 60 * 1000L;

    private final DataHub hub;
    private final Handler main;
    private final Prefs prefs;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();

    private Context ctx;
    private BroadcastReceiver netWatcher;
    private boolean started;

    /** 一次只允许一个请求在跑（poll 与手动刷新会撞车）。 */
    private volatile boolean busy;
    private long lastAttemptMs;

    /* v1.9.30：上一次成功取天气时用的位置，用于“移动超过 5km 就刷新”。
     * 后台线程写、主线程读，加 volatile 保证可见性。 */
    private volatile double lastFetchLat = Double.NaN, lastFetchLon = Double.NaN;
    private volatile boolean lastFetchPosValid;

    private final Runnable poll = new Runnable() {
        public void run() {
            if (!started) return;
            if (shouldRefresh()) fetch(null);
            main.postDelayed(this, POLL_MS);
        }
    };

    public WeatherProvider(DataHub hub, Handler main) {
        this.hub = hub;
        this.main = main;
        this.prefs = hub.prefs();
    }

    public void start() {
        if (started) return;
        ctx = VehicleProvider.AppCtx.get();
        if (ctx == null) return;
        started = true;

        /* 先把上次成功的快照读出来——冷启动就能显示，不用等网络 */
        restoreCache();
        hub.notifyWeatherPublic();

        /* v2.1.0：冷启动按缓存的“墙钟年龄”判断，而不是 lastAttemptMs=0 与开机计时比较。
         * 2026-10-20 实车：车机 17:05 重启后开机不到 30 分钟，shouldRefresh 认为
         * “30 分钟还没到”，17:27 仍显示 13:15 的旧天气。这里把 lastAttemptMs 拉到
         * 该刷新的位置，第一次 poll（+4s）就会取新数据。 */
        long cacheAge = hub.weather.fetchedAtMs > 0
                ? System.currentTimeMillis() - hub.weather.fetchedAtMs
                : Long.MAX_VALUE;
        if (hub.weather.ok() && cacheAge > FRESH_MS) {
            lastAttemptMs = SystemClock.elapsedRealtime() - FRESH_MS;
            hub.logPublic("WEA", "冷启动缓存 " + (cacheAge / 60000) + " 分钟 → 立即刷新");
        } else if (!hub.weather.ok()) {
            lastAttemptMs = SystemClock.elapsedRealtime() - RETRY_MS;
        }

        /* 网络恢复时立刻试一次（手机热点刚连上那种场景） */
        netWatcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                if (shouldRefresh()) fetch(null);
            }
        };
        IntentFilter f = new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
        try {
            ctx.registerReceiver(netWatcher, f);
        } catch (Throwable ignored) {
        }

        main.postDelayed(poll, 4000);
    }

    public void stop() {
        started = false;
        main.removeCallbacks(poll);
        if (netWatcher != null && ctx != null) {
            try {
                ctx.unregisterReceiver(netWatcher);
            } catch (Throwable ignored) {
            }
        }
        netWatcher = null;
    }

    /* ================= 对外 ================= */

    /** 手动刷新（设置页/出行卡点击）。回调在主线程。 */
    public void refreshNow(final Done done) {
        if (!started) {
            if (done != null) done.onDone(false, "天气服务未启动");
            return;
        }
        fetch(done);
    }

    /** 设置页选城市：adcode = 0 表示回到自动定位。 */
    public void setManualCity(int adcode, String name) {
        prefs.setWeatherManual(adcode, name == null ? "" : name);
        lastFetchPosValid = false;
        // 手动改城市后缓存作废，避免旧城市的数据先闪一下
        hub.weather.clear();
        hub.notifyWeatherPublic();
        lastAttemptMs = 0;
        fetch(null);
    }

    public String manualCityName() {
        return prefs.getWeatherManualName();
    }

    public int manualCityAdcode() {
        return prefs.getWeatherManualAdcode();
    }

    /* ================= 调度 ================= */

    private boolean shouldRefresh() {
        if (busy) return false;
        if (!hasNetwork()) return false;
        long now = SystemClock.elapsedRealtime();
        /* v2.1.0：缓存墙钟年龄超过 30 分钟就刷新，避免冷启动后一直拿旧数据。 */
        if (hub.weather.ok() && hub.weather.fetchedAtMs > 0
                && System.currentTimeMillis() - hub.weather.fetchedAtMs > FRESH_MS) {
            return true;
        }
        long min = hub.weather.ok() ? FRESH_MS : RETRY_MS;
        if (now - lastAttemptMs >= min) return true;
        /* v1.9.30：跟随高德/GPS 位置——移动超过 5km 且距上次请求 >=5 分钟，
         * 也触发一次；城市/adcode 变化会在这次请求里被 regeo 识别出来。 */
        if (now - lastAttemptMs < 5 * 60 * 1000L) return false;
        if (!lastFetchPosValid) return false;
        double[] ll = currentLocation();
        if (ll == null) return false;
        return distanceMeters(lastFetchLat, lastFetchLon, ll[1], ll[0]) > 5000;
    }

    /** v1.9.30：优先高德 10001 车辆位置，其次系统 GPS/网络。返回 {lon, lat}。 */
    private double[] currentLocation() {
        double[] ll = amapLocation();
        if (ll == null) ll = lastLocation();
        return ll;
    }

    private double[] amapLocation() {
        DataHub.CarPos p = hub.carPos;
        synchronized (p) {
            if (!p.valid()) return null;
            if (SystemClock.elapsedRealtime() - p.updatedMs > 60000) return null;
            return new double[]{p.lon, p.lat};
        }
    }

    /** 球面距离（米）。 */
    private static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000d;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private boolean hasNetwork() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable t) {
            return true;   // 拿不到状态就别挡着，让请求自己去失败
        }
    }

    /* ================= 取数 ================= */

    private void fetch(final Done done) {
        if (busy) {
            if (done != null) done.onDone(false, "正在获取天气…");
            return;
        }
        busy = true;
        lastAttemptMs = SystemClock.elapsedRealtime();
        hub.weather.loading = true;

        bg.execute(new Runnable() {
            public void run() {
                boolean ok = false;
                String msg = "天气获取失败";
                try {
                    if (!hasNetwork()) {
                        msg = "当前没有网络";
                    } else {
                        msg = doFetch();
                        ok = hub.weather.ok();
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "fetch: " + t);
                    msg = "天气获取失败";
                    ok = false;
                } finally {
                    busy = false;
                    hub.weather.loading = false;
                    final boolean fOk = ok;
                    final String fMsg = msg;
                    main.post(new Runnable() {
                        public void run() {
                            hub.notifyWeatherPublic();
                            if (done != null) done.onDone(fOk, fMsg);
                        }
                    });
                }
            }
        });
    }

    /** 后台线程。返回给用户看的一句话。 */
    private String doFetch() {
        /* 1. 定 adcode */
        int[] cands;
        String city;
        double[] usedPos = null;
        int manual = prefs.getWeatherManualAdcode();
        if (manual > 0) {
            cands = new int[]{manual};
            city = prefs.getWeatherManualName();
        } else {
            /* v1.9.30：优先高德 10001 的车辆经纬度（和 regeo 同一坐标系），
             * 其次系统 GPS/网络，最后才 IP。实车日志里 ip-api.com 的 DNS 是失败的，
             * 所以 ipapi.co 放在前面。 */
            String src = "高德";
            double[] ll = amapLocation();
            if (ll == null) {
                src = "GPS";
                ll = lastLocation();
            }
            if (ll == null) {
                src = "IP(ipapi.co)";
                ll = ipLocation2();
            }
            if (ll == null) {
                src = "IP(ip-api)";
                ll = ipLocation();
            }

            if (ll == null) {
                /* 定不了位：退回上次成功用的 adcode，总比没有强 */
                int cached = prefs.getWeatherAdcode();
                if (cached > 0) {
                    cands = new int[]{cached};
                    city = prefs.getWeatherCity();
                    hub.logPublic("WEA", "定位失败 → 用上次的 adcode=" + cached);
                } else {
                    hub.logPublic("WEA", "定位失败且没有历史 adcode，天气不可用");
                    return "定位失败，天气不可用";
                }
            } else {
                hub.logPublic("WEA", "定位源=" + src + " " + ll[0] + "," + ll[1] + " → 反查城市");
                JSONObject re = regeo(ll[0], ll[1]);
                if (re == null) {
                    int cached = prefs.getWeatherAdcode();
                    if (cached > 0) {
                        cands = new int[]{cached};
                        city = prefs.getWeatherCity();
                        hub.logPublic("WEA", "反查失败 → 用上次的 adcode=" + cached);
                    } else {
                        return "定位解析失败，天气不可用";
                    }
                } else {
                    city = re.optString("city");
                    if (city == null || city.length() == 0) city = re.optString("province");
                    cands = candidates(re);
                    if (cands.length == 0) return "定位解析失败，天气不可用";
                    usedPos = ll;
                }
            }
        }

        /* 2. 逐个候选 adcode 取天气 */
        for (int i = 0; i < cands.length; i++) {
            int adcode = cands[i];
            String body = httpGet(URL_WEATHER + adcode);
            if (body == null) return "天气获取失败（网络）";
            if (parseWeather(body, city)) {
                prefs.setWeatherAdcode(adcode);
                prefs.setWeatherCity(city == null ? "" : city);
                persistCache();
                if (usedPos != null) {
                    lastFetchLat = usedPos[1];
                    lastFetchLon = usedPos[0];
                    lastFetchPosValid = true;
                }
                hub.logPublic("WEA", "天气 " + city + " " + hub.weather.text + " "
                        + hub.weather.temp + "° " + hub.weather.tempMin + "~"
                        + hub.weather.tempMax + "° (" + hub.weather.reportTime
                        + ", adcode=" + adcode + ")");
                return "天气已更新：" + city + " " + hub.weather.temp + "° "
                        + hub.weather.text;
            }
        }
        hub.logPublic("WEA", "天气接口没有该城市的返回，adcode 候选=" + cands.length);
        return "该地区暂无天气数据";
    }

    /* ---------- 定位 ---------- */

    /**
     * 系统上次已知位置。车机的 GPS 是否对第三方开放没有实车结论，
     * 所以这里只读"已知位置"（不订阅更新，避免在车机上拉起一个可能永远不回调的监听），
     * 拿不到就交给 IP 定位。
     */
    private double[] lastLocation() {
        try {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return null;
            String[] providers = {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER};
            long now = System.currentTimeMillis();
            for (String p : providers) {
                Location l = null;
                try {
                    l = lm.getLastKnownLocation(p);
                } catch (Throwable ignored) {
                }
                if (l == null) continue;
                if (now - l.getTime() > LOC_FRESH_MS) continue;
                return new double[]{l.getLongitude(), l.getLatitude()};
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** IP 定位（不需要权限，车机走热点/4G 时按出口 IP 判城市）。 */
    private double[] ipLocation() {
        String body = httpGet(URL_IP);
        if (body == null) return null;
        try {
            JSONObject o = new JSONObject(body);
            if (!"success".equals(o.optString("status"))) return null;
            double lat = o.optDouble("lat", Double.NaN);
            double lon = o.optDouble("lon", Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            return new double[]{lon, lat};
        } catch (Throwable t) {
            return null;
        }
    }

    /** 备用 IP 定位（第一个挂了才走这里）。 */
    private double[] ipLocation2() {
        String body = httpGet("https://ipapi.co/json/");
        if (body == null) return null;
        try {
            JSONObject o = new JSONObject(body);
            double lat = o.optDouble("latitude", Double.NaN);
            double lon = o.optDouble("longitude", Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
            return new double[]{lon, lat};
        } catch (Throwable t) {
            return null;
        }
    }

    private JSONObject regeo(double lon, double lat) {
        String body = httpGet(URL_REGEO + lon + "&latitude=" + lat);
        if (body == null) return null;
        try {
            JSONObject root = new JSONObject(body);
            if (!"1".equals(root.optString("status"))) return null;
            JSONObject d = root.optJSONObject("data");
            if (d == null || !"1".equals(d.optString("code"))) return null;
            return d;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * adcode 候选：城市级 → 区级 → 省级。
     * 直辖市的"市辖区"码（110100 / 310100 / 500100 …）在天气接口里查不到，
     * 所以不能只用 cityadcode。
     */
    private static int[] candidates(JSONObject re) {
        int city = num(re, "cityadcode");
        int dist = num(re, "adcode");
        int prov = num(re, "provinceadcode");
        java.util.ArrayList<Integer> out = new java.util.ArrayList<Integer>();
        addIf(out, city);
        addIf(out, dist);
        addIf(out, prov);
        int[] arr = new int[out.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
        return arr;
    }

    private static void addIf(java.util.ArrayList<Integer> list, int v) {
        if (v <= 0) return;
        if (!list.contains(Integer.valueOf(v))) list.add(Integer.valueOf(v));
    }

    private static int num(JSONObject o, String key) {
        try {
            return Integer.parseInt(o.optString(key, "0").trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    /* ---------- 解析 ---------- */

    private boolean parseWeather(String body, String city) {
        try {
            JSONObject root = new JSONObject(body);
            if (!"1".equals(root.optString("status"))) return false;
            JSONObject d = root.optJSONObject("data");
            if (d == null || !"1".equals(d.optString("code"))) return false;
            JSONArray arr = d.optJSONArray("data");
            if (arr == null || arr.length() == 0) return false;
            JSONObject today = arr.optJSONObject(0);
            if (today == null) return false;

            JSONObject live = today.optJSONObject("live");
            DataHub.Weather w = hub.weather;
            synchronized (w) {
                w.city = city == null ? "" : city;
                w.text = live == null ? "" : live.optString("weather_name");
                w.code = live == null ? -1 : parseInt(live.optString("weather_code"), -1);
                w.temp = live == null ? Integer.MIN_VALUE
                        : parseInt(live.optString("temperature"), Integer.MIN_VALUE);
                w.reportTime = today.optString("report_time");
                w.tempMax = Integer.MIN_VALUE;
                w.tempMin = Integer.MIN_VALUE;
                w.windDir = "";
                w.windPower = "";

                JSONArray fc = today.optJSONArray("forecast_data");
                if (fc != null) {
                    // daynight 0 = 白天，1 = 夜间；取白天那条的风向与温度区间
                    for (int i = 0; i < fc.length(); i++) {
                        JSONObject f = fc.optJSONObject(i);
                        if (f == null) continue;
                        if (i == 0 || f.optInt("daynight", 0) == 0) {
                            w.windDir = f.optString("wind_direction_desc");
                            w.windPower = f.optString("wind_power_desc");
                            w.tempMax = parseInt(f.optString("max_temp"), Integer.MIN_VALUE);
                            w.tempMin = parseInt(f.optString("min_temp"), Integer.MIN_VALUE);
                        }
                        if (f.optInt("daynight", 0) == 0) break;
                    }
                }
                w.updatedMs = SystemClock.elapsedRealtime();
                w.fetchedAtMs = System.currentTimeMillis();
                w.failMsg = "";
            }
            return w.text != null && w.text.length() > 0;
        } catch (Throwable t) {
            Log.w(TAG, "parse: " + t);
            return false;
        }
    }

    private static int parseInt(String s, int def) {
        try {
            return (int) Float.parseFloat(s.trim());
        } catch (Throwable t) {
            return def;
        }
    }

    /* ---------- HTTP ---------- */

    private String httpGet(String url) {
        String body = tryGet(url, false);
        if (body == null && url.startsWith("https://")) {
            // API 19 的 HttpsURLConnection 默认只谈到 TLSv1.0，个别网关会拒；这里补一枪 TLSv1.2
            body = tryGet(url, true);
        }
        return body;
    }

    private String tryGet(String url, boolean forceTls12) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(CONNECT_TIMEOUT);
            c.setReadTimeout(READ_TIMEOUT);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "*/*");
            c.setInstanceFollowRedirects(true);
            if (forceTls12 && c instanceof javax.net.ssl.HttpsURLConnection) {
                javax.net.ssl.SSLContext sc = javax.net.ssl.SSLContext.getInstance("TLSv1.2");
                sc.init(null, null, null);
                ((javax.net.ssl.HttpsURLConnection) c).setSSLSocketFactory(sc.getSocketFactory());
            }
            int code = c.getResponseCode();
            if (code != 200) {
                Log.w(TAG, "http " + code + " " + url);
                return null;
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            Log.w(TAG, "get " + url + ": " + t);
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /* ---------- 缓存（跨重启） ---------- */

    private void persistCache() {
        try {
            DataHub.Weather w = hub.weather;
            JSONObject o = new JSONObject();
            synchronized (w) {
                o.put("city", w.city);
                o.put("text", w.text);
                o.put("code", w.code);
                o.put("temp", w.temp);
                o.put("tmax", w.tempMax);
                o.put("tmin", w.tempMin);
                o.put("wind", w.windDir);
                o.put("power", w.windPower);
                o.put("rt", w.reportTime);
                o.put("at", w.fetchedAtMs);
            }
            prefs.setWeatherCache(o.toString());
        } catch (Throwable ignored) {
        }
    }

    private void restoreCache() {
        String s = prefs.getWeatherCache();
        if (s == null || s.length() == 0) return;
        try {
            JSONObject o = new JSONObject(s);
            DataHub.Weather w = hub.weather;
            synchronized (w) {
                w.city = o.optString("city");
                w.text = o.optString("text");
                w.code = o.optInt("code", -1);
                w.temp = o.optInt("temp", Integer.MIN_VALUE);
                w.tempMax = o.optInt("tmax", Integer.MIN_VALUE);
                w.tempMin = o.optInt("tmin", Integer.MIN_VALUE);
                w.windDir = o.optString("wind");
                w.windPower = o.optString("power");
                w.reportTime = o.optString("rt");
                w.fetchedAtMs = o.optLong("at", 0L);
                w.updatedMs = SystemClock.elapsedRealtime();
            }
        } catch (Throwable ignored) {
        }
    }
}
