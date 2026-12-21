package io.github.ybshayu.ns.ui.page;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.data.WallpaperStore;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;
import io.github.ybshayu.ns.ui.WallpaperView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 壁纸页（规范 §5/§9 + 对齐 参考桌面）。
 *
 * - 昼夜双槽：预设渐变（昼 3 / 夜 2）+ 用户图片；点=设昼间，长按=设夜间
 * - 每槽独立「恢复默认」按钮
 * - 「我的图片」网格 + 「添加壁纸」打开**内置文件选择器**（逐层浏览，不自动递归扫描）
 * - 缩略图 LRU 缓存 + 双线程解码，U 盘插拔自动清缓存
 * - 冷启动时把还在 U 盘上的旧壁纸路径迁回内部存储
 */
public class WallpaperPage extends Page {

    public interface Listener {
        void onWallpaperChanged();
        void onModeChanged(int mode);
        void toast(String msg);
    }

    /* ---------- 缩略图：全页共用一个缓存与线程池 ---------- */
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<String, Bitmap>(24);
    private static final ExecutorService THUMB_POOL = Executors.newFixedThreadPool(2);

    /* v1.9.24：自动扫描上限与壁纸门槛（横屏、至少 1280×720、≤30MB） */
    private static final int SCAN_MAX_RESULTS = 240;
    private static final int SCAN_MAX_VISITED = 6000;
    private static final int SCAN_MIN_W = 1280, SCAN_MIN_H = 720;
    private static final long SCAN_MAX_BYTES = 30L * 1024 * 1024;

    private final LinearLayout dayThumbs;
    private final LinearLayout nightThumbs;
    private final LinearLayout mineGrid;
    private final LinearLayout modeRow;
    private final LinearLayout rightBtns;
    private final TextView entryLabel;
    private final TextView daySlotName, nightSlotName;
    private final Handler main = new Handler(Looper.getMainLooper());

    /* v1.0.3：动态壁纸（MP4）面板 + 视频选择浮层 */
    private LinearLayout videoLib;
    private TextView videoState, videoOffBtn;
    private FrameLayout videoPicker;
    private LinearLayout videoPickerList;
    private TextView videoPickerPath;

    private Listener listener;
    private Prefs prefs;

    /* 文件选择器状态 */
    private FrameLayout picker;
    private LinearLayout pickerList;
    private TextView pickerPath;
    private File pickerDir;
    private final List<String> picked = new ArrayList<String>();
    private TextView pickedCount;
    private long lastSlotResetAt;

    /* v1.9.24：自动扫描（U 盘 + 车机）的取消令牌；切到手动目录时作废旧扫描结果 */
    private volatile int scanToken;

    /** 一张扫描命中的壁纸（缓存分辨率与来源，网格直接用，避免 UI 线程重复解码）。 */
    private static final class ScanItem {
        final File file;
        final int w, h;
        final boolean usb;
        ScanItem(File f, int w, int h, boolean usb) {
            this.file = f; this.w = w; this.h = h; this.usb = usb;
        }
    }

    private BroadcastReceiver mediaWatcher;

    public WallpaperPage(Context c) {
        super(c, "壁纸", "点=设昼间 · 长按=设夜间");

        LinearLayout wrap = Ui.row(c);
        body.addView(wrap, Ui.lp(LayoutParams.MATCH_PARENT, 0, 1f));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout slots = Ui.col(c);
        sv.addView(slots, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        /* ---- 壁纸模式 ---- */
        FrameLayout mp = panel(c);
        LinearLayout mc = Ui.col(c);
        mp.addView(mc, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout modeArea = Ui.row(c);
        modeArea.setGravity(Gravity.TOP);
        LinearLayout leftCol = Ui.col(c);
        leftCol.addView(panelTitle(c, "壁纸模式"));
        modeRow = Ui.row(c);
        leftCol.addView(modeRow, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));
        LinearLayout rightCol = Ui.col(c);
        entryLabel = panelTitle(c, "添加壁纸入口");
        rightCol.addView(entryLabel);
        rightBtns = Ui.row(c);
        rightCol.addView(rightBtns, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));
        modeArea.addView(leftCol);
        modeArea.addView(rightCol, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 22, 0, 0, 0));
        mc.addView(modeArea, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));
        slots.addView(mp, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        /* ---- 昼间槽 ---- */
        FrameLayout dp = panel(c);
        LinearLayout dc = Ui.col(c);
        dp.addView(dc, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout dHead = Ui.row(c);
        dHead.setGravity(Gravity.CENTER_VERTICAL);
        dHead.addView(panelTitle(c, "昼间壁纸"));
        dHead.addView(Ui.spacer(c));
        daySlotName = Ui.text(c, "", 11, Palette.TX, false);
        daySlotName.setAlpha(0.5f);
        dHead.addView(daySlotName, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        dHead.addView(resetBtn(c, false));
        dc.addView(dHead, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        dayThumbs = Ui.row(c);
        dc.addView(dayThumbs, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));
        slots.addView(dp, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 14, 0, 0));

        /* ---- 夜间槽 ---- */
        FrameLayout np = panel(c);
        LinearLayout nc = Ui.col(c);
        np.addView(nc, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout nHead = Ui.row(c);
        nHead.setGravity(Gravity.CENTER_VERTICAL);
        nHead.addView(panelTitle(c, "夜间壁纸"));
        nHead.addView(Ui.spacer(c));
        nightSlotName = Ui.text(c, "", 11, Palette.TX, false);
        nightSlotName.setAlpha(0.5f);
        nHead.addView(nightSlotName, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        nHead.addView(resetBtn(c, true));
        nc.addView(nHead, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        nightThumbs = Ui.row(c);
        nc.addView(nightThumbs, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));
        slots.addView(np, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 14, 0, 0));

        /* ---- 动态壁纸（MP4，v1.0.3） ---- */
        FrameLayout vp = panel(c);
        LinearLayout vc = Ui.col(c);
        vp.addView(vc, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout vHead = Ui.row(c);
        vHead.setGravity(Gravity.CENTER_VERTICAL);
        vHead.addView(panelTitle(c, "动态壁纸"));
        TextView pickVideo = Ui.text(c, "添加视频", 13, Palette.TX, true);
        pickVideo.setBackground(Ui.glass(11f, 0x1AFFFFFF, 0x33FFFFFF));
        pickVideo.setPadding(15, 8, 15, 8);
        pickVideo.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showVideoPicker();
            }
        });
        vHead.addView(pickVideo, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0f, 12, 0, 0, 0));
        vHead.addView(Ui.spacer(c));
        videoState = Ui.text(c, "", 11, Palette.TX, false);
        videoState.setAlpha(0.5f);
        vHead.addView(videoState, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        videoOffBtn = Ui.text(c, "停用", 13, Palette.TX, false);
        videoOffBtn.setBackground(Ui.glass(11f, 0x14FFFFFF, 0x26FFFFFF));
        videoOffBtn.setPadding(15, 8, 15, 8);
        videoOffBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                prefs.setVideoWallpaperOn(false);
                rebuild();
                if (listener != null) {
                    listener.onWallpaperChanged();
                    listener.toast("动态壁纸已停用，回到静态壁纸");
                }
            }
        });
        vHead.addView(videoOffBtn, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0));
        vc.addView(vHead, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        /* 已导入的视频：点一下就切过去（不用再插一次 U 盘）。
         * 纵向 4 列换行网格，复用页面竖向滚动，条数不再被单行/6 条限制。 */
        videoLib = Ui.col(c);
        vc.addView(videoLib, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));

        TextView vHint = Ui.text(c, "只收 H.264（AVC）编码，支持 MP4/MKV/AVI/RMVB/FLV 等，1080p 以内、单个 ≤150MB；"
                + "支持实况图（JPG + 同目录配套动态文件）。"
                + "导入后复制到车机存储，拔 U 盘不影响。声音不播放。"
                + "点视频卡即切换；长按视频卡可删除。", 11, Palette.TX, false);
        vHint.setAlpha(0.45f);
        vHint.setLineSpacing(0, 1.5f);
        vc.addView(vHint, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 8, 0, 0));

        slots.addView(vp, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 14, 0, 0));

        /* ---- 我的图片 ---- */
        FrameLayout ip = panel(c);
        LinearLayout ic = Ui.col(c);
        ip.addView(ic, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        /* v2.7.2：「＋ 添加」从面板末尾提到标题行；v1.0.4：胶囊放到标题左侧一组（不再靠右）。 */
        LinearLayout mineHead = Ui.row(c);
        mineHead.setGravity(Gravity.CENTER_VERTICAL);
        mineHead.addView(panelTitle(c, "静态壁纸"));
        TextView add = Ui.text(c, "添加壁纸", 13, Palette.TX, true);
        add.setBackground(Ui.glass(11f, 0x1AFFFFFF, 0x33FFFFFF));
        add.setPadding(15, 8, 15, 8);
        add.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showPicker();
            }
        });
        mineHead.addView(add, Ui.lpm(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, 0f, 12, 0, 0, 0));
        ic.addView(mineHead, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        mineGrid = Ui.col(c);
        ic.addView(mineGrid, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 10, 0, 0));

        TextView hint = Ui.text(c, "点缩略图设为昼间，长按设为夜间，右上角 × 删除。"
                + "导入后存车机内部存储，拔 U 盘不影响。", 11, Palette.TX, false);
        hint.setAlpha(0.45f);
        hint.setLineSpacing(0, 1.5f);
        ic.addView(hint, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 8, 0, 0));
        slots.addView(ip, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 14, 0, 0));

        wrap.addView(sv, Ui.lp(0, LayoutParams.MATCH_PARENT, 1f));

        /* v2.7.2：右侧 280 宽说明列整列删除（用户要求）—— 占着宽度把缩略图挤窄，
         * 三条内容里前两条设置页/壁纸模式区已有对应 UI，第三条是行为说明。 */

        /* U 盘插拔 → 清缩略图缓存并重建 */
        mediaWatcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String a = intent.getAction();
                if (a != null && a.endsWith("MEDIA_MOUNTED")) {
                    THUMB_CACHE.evictAll();
                    main.postDelayed(new Runnable() {
                        public void run() {
                            rebuild();
                        }
                    }, 2000);
                }
            }
        };
        IntentFilter mf = new IntentFilter();
        mf.addAction("android.intent.action.MEDIA_MOUNTED");
        mf.addDataScheme("file");
        try {
            c.registerReceiver(mediaWatcher, mf);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        try {
            if (mediaWatcher != null) getContext().unregisterReceiver(mediaWatcher);
        } catch (Throwable ignored) {
        }
        mediaWatcher = null;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** v2.4.5：调试用 —— 直接打开文件选择器（手机上 adb 点击被系统拦，用它截图核对布局）。 */
    public void openPickerForDebug() {
        showPicker();
    }

    /** 调试用 —— 直接导入指定路径视频（adb 点击被拦时绕过选择器）。 */
    public void debugImportVideo(String src) {
        if (src != null && src.length() > 0) applyVideo(src);
    }

    /** 调试用 —— 删除当前已导入的视频并退回静态壁纸（绕过被拦的点击）。 */
    public void debugDeleteCurrentVideo() {
        if (prefs == null) return;
        String p = prefs.getVideoWallpaper();
        if (p != null && p.length() > 0) deleteVideo(p);
    }

    /** 调试用 —— 直接弹出视频删除确认框（核对弹窗布局）。 */
    public void debugOpenVideoDelete() {
        if (prefs == null) return;
        java.util.List<File> vids = WallpaperStore.listVideos(getContext());
        if (!vids.isEmpty()) confirmDeleteVideo(vids.get(1 % vids.size()));
    }

    /** 离开页面时收起浮层（删除确认 / 文件选择器）。 */
    public void dismissOverlays() {
        dismissDeleteOverlay();
        if (picker != null) picker.setVisibility(GONE);
        if (videoPicker != null) videoPicker.setVisibility(GONE);
    }

    public void bind(Prefs p) {
        prefs = p;
        rebuild();
        migrateLegacyAsync();   // 冷启动：旧 U 盘路径迁回内部存储（**后台线程**）
    }

    /**
     * 壁纸抢救放后台跑（参考桌面的 rescueAsync）。
     *
     * 抢救要递归扫 U 盘找同名文件（深度 2），放主线程会在车机上卡启动；
     * 参考桌面为此专门挪到 wpExec 线程，并且**只有 prefs 真的变了才重载界面**。
     */
    private void migrateLegacyAsync() {
        final Context app = getContext().getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                final boolean changed = migrateLegacy(app);
                if (!changed) return;
                main.post(new Runnable() {
                    public void run() {
                        rebuild();
                        if (listener != null) listener.onWallpaperChanged();
                    }
                });
            }
        }, "wp-rescue").start();
    }

    /* ================= 重建 ================= */

    public void rebuild() {
        if (prefs == null) return;
        Context c = getContext();

        /* 模式 */
        modeRow.removeAllViews();
        int mode = prefs.getWallpaperMode();
        String[] labels = {"自动", "白天", "夜间"};
        for (int i = 0; i < labels.length; i++) {
            final int m = i;
            TextView t = Ui.text(c, labels[i], 14, Palette.TX, mode == i);
            t.setBackground(Ui.glass(13f, mode == i ? 0x3D4DA3FF : Palette.CHIP_BG,
                    mode == i ? Palette.ACC : Palette.CHIP_BD));
            t.setPadding(20, 11, 20, 11);
            t.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    prefs.setWallpaperMode(m);
                    rebuild();
                    if (listener != null) listener.onModeChanged(m);
                }
            });
            modeRow.addView(t, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                    0, i == 0 ? 0 : 10, 0, 0, 0));
        }

        /* 快捷添加：静态 / 动态（胶囊与左侧模式胶囊同尺寸、同风格，分栏对齐） */
        rightBtns.removeAllViews();
        TextView addStatic = Ui.text(c, "添加静态壁纸", 14, Palette.TX, false);
        addStatic.setBackground(Ui.glass(13f, Palette.CHIP_BG, Palette.CHIP_BD));
        addStatic.setPadding(20, 11, 20, 11);
        addStatic.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showPicker();
            }
        });
        TextView addDynamic = Ui.text(c, "添加动态壁纸", 14, Palette.TX, false);
        addDynamic.setBackground(Ui.glass(13f, Palette.CHIP_BG, Palette.CHIP_BD));
        addDynamic.setPadding(20, 11, 20, 11);
        addDynamic.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                showVideoPicker();
            }
        });
        rightBtns.addView(addStatic, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 0, 0, 12, 0));
        rightBtns.addView(addDynamic, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                0, 0, 0, 0, 0));

        daySlotName.setText(slotLabel(false));
        nightSlotName.setText(slotLabel(true));

        fillPresets(dayThumbs, WallpaperView.DAY_PRESETS, false);
        fillPresets(nightThumbs, WallpaperView.NIGHT_PRESETS, true);
        fillMine();
        refreshVideoPanel();
    }

    /* ================= 动态壁纸（MP4，v1.0.3） ================= */

    private void refreshVideoPanel() {
        if (videoState == null || videoLib == null) return;
        String path = prefs.getVideoWallpaper();
        boolean on = prefs.isVideoWallpaperOn() && path != null && path.length() > 0
                && new File(path).isFile();
        if (on) {
            videoState.setText("使用中 · " + new File(path).getName());
        } else if (path != null && path.length() > 0 && new File(path).isFile()) {
            videoState.setText("已关闭 · " + new File(path).getName());
        } else {
            videoState.setText("未启用");
        }
        videoOffBtn.setVisibility(on ? View.VISIBLE : View.GONE);

        /* 已导入视频列表：点一下直接切过去；纵向 4 列换行，全部渲染 */
        videoLib.removeAllViews();
        java.util.List<File> vids = WallpaperStore.listVideos(getContext());
        if (vids.isEmpty()) return;
        Context c = getContext();
        final int cols = 4;
        for (int i = 0; i < vids.size(); i += cols) {
            LinearLayout row = Ui.row(c);
            for (int j = 0; j < cols; j++) {
                int idx = i + j;
                if (idx >= vids.size()) {
                    row.addView(Ui.spacer(c), Ui.lpm(0, 1, 1f, j == 0 ? 0 : 10, 0, 0, 0));
                    continue;
                }
                final File f = vids.get(idx);
                boolean cur = on && f.getAbsolutePath().equals(path);
                FrameLayout box = Ui.frame(c);
                box.setBackground(Ui.glass(12f, cur ? 0x3D4DA3FF : 0x14FFFFFF,
                        cur ? Palette.ACC : 0x1FFFFFFF));
                LinearLayout col = Ui.col(c);
                col.setGravity(Gravity.CENTER);
                box.addView(col, new FrameLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
                col.addView(Ui.icon(c, IconPaths.PLAY, 22, Palette.TX),
                        Ui.lpm(22, 22, 0, 0, 8, 0, 0));
                TextView nm = Ui.text(c, f.getName(), 10, Palette.TX, false);
                nm.setSingleLine(true);
                nm.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
                nm.setGravity(Gravity.CENTER);
                nm.setAlpha(cur ? 1f : 0.7f);
                col.addView(nm, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 4, 6, 4, 4));
                box.setOnClickListener(new OnClickListener() {
                    public void onClick(View v) {
                        prefs.setVideoWallpaper(f.getAbsolutePath());
                        prefs.setVideoWallpaperOn(true);
                        rebuild();
                        if (listener != null) {
                            listener.onWallpaperChanged();
                            listener.toast("动态壁纸已切换为 " + f.getName());
                        }
                    }
                });
                /* 点=切换已经占用了手势，删除走长按（v1.0.3，用户要求）。 */
                box.setOnLongClickListener(new View.OnLongClickListener() {
                    public boolean onLongClick(View v) {
                        confirmDeleteVideo(f);
                        return true;
                    }
                });
                row.addView(box, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, j == 0 ? 0 : 10, 0, 0, 0));
            }
            videoLib.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                    0, 0, i == 0 ? 0 : 10, 0, 0));
        }
    }

    /* ---------- 视频选择浮层（只列 MP4，点一行 = 校验 → 导入 → 启用） ---------- */

    private void showVideoPicker() {
        Context c = getContext();
        if (videoPicker != null) {
            videoPicker.setVisibility(VISIBLE);
            startVideoScan();
            return;
        }
        videoPicker = Ui.frame(c);
        videoPicker.setBackgroundColor(0xF2080B12);
        videoPicker.setPadding(28, 80, 28, 28 + DOCK_SPACE);

        LinearLayout col = Ui.col(c);
        videoPicker.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView close = Ui.text(c, "关闭", 14, Palette.TX, false);
        close.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        close.setPadding(14, 8, 14, 8);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                videoPicker.setVisibility(GONE);
            }
        });
        head.addView(close);
        videoPickerPath = Ui.text(c, "", 15, Palette.TX, true);
        videoPickerPath.setSingleLine(true);
        videoPickerPath.setEllipsize(android.text.TextUtils.TruncateAt.START);
        head.addView(videoPickerPath, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 16, 0, 0, 0));
        col.addView(head, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout quick = Ui.row(c);
        String[][] dirs = {{"U 盘", udiskRoot()}, {"下载", "/sdcard/Download"},
                {"相册", "/sdcard/Pictures"}, {"视频", "/sdcard/Movies"}, {"根目录", "/sdcard"}};
        for (String[] s : dirs) {
            if (s[1] == null || !new File(s[1]).isDirectory()) continue;
            final String dir = s[1];
            TextView t = Ui.text(c, s[0], 12, Palette.TX, false);
            t.setBackground(Ui.glass(999f, 0x14FFFFFF, 0x1AFFFFFF));
            t.setPadding(14, 7, 14, 7);
            t.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    openVideoDir(new File(dir));
                }
            });
            quick.addView(t, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        }
        col.addView(quick, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        videoPickerList = Ui.col(c);
        videoPickerList.setPadding(0, 0, 0, 26);
        sv.addView(videoPickerList, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(sv, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 0, 0, 0));

        addView(videoPicker, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        startVideoScan();
    }

    private static boolean isVideoFile(File f) {
        if (f == null || !f.isFile()) return false;
        if (WallpaperStore.isVideoFileExt(f.getName())) return true;
        /* 实况图 JPG：同目录有配套动态文件才列入，否则按静态图片处理。 */
        return WallpaperStore.isImageFileExt(f.getName())
                && WallpaperStore.findLivePhotoCompanion(f) != null;
    }

    /** 体积文案：1MB 以下给 KB，否则一位小数。直接整除会让 0.8MB 显示成「0MB」。 */
    private static String sizeText(long bytes) {
        if (bytes < 1024L * 1024L) return Math.max(1, bytes / 1024) + "KB";
        return String.format(java.util.Locale.US, "%.1fMB", bytes / 1048576f);
    }

    /** 逐层浏览某个目录里的 MP4（和图片选择器的操作习惯保持一致）。 */
    private void openVideoDir(final File dir) {
        if (dir == null || !dir.isDirectory() || videoPickerList == null) return;
        scanToken++;   // 作废还在跑的自动扫描
        videoPickerPath.setText(dir.getAbsolutePath());
        videoPickerList.removeAllViews();
        final Context c = getContext();

        final File parent = dir.getParentFile();
        if (parent != null && parent.canRead()) {
            LinearLayout up = Ui.row(c);
            up.setGravity(Gravity.CENTER_VERTICAL);
            up.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));
            up.setPadding(16, 12, 16, 12);
            up.addView(Ui.icon(c, IconPaths.UP, 18, Palette.TX), Ui.lpm(18, 18, 0, 0, 0, 10, 0));
            up.addView(Ui.text(c, "返回上级", 14, Palette.TX, false));
            up.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    openVideoDir(parent);
                }
            });
            videoPickerList.addView(up, Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 8, 0));
        }

        File[] fs = dir.listFiles();
        if (fs == null) {
            videoPickerList.addView(Ui.text(c, "无法读取该目录", 13, Palette.TX, false),
                    Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));
            return;
        }
        List<File> subDirs = new ArrayList<File>();
        List<File> vids = new ArrayList<File>();
        for (File f : fs) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) subDirs.add(f);
            else if (isVideoFile(f)) vids.add(f);
        }
        Comparator<File> byName = new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        };
        Collections.sort(subDirs, byName);
        Collections.sort(vids, byName);

        for (final File d : subDirs) {
            LinearLayout row = Ui.row(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));
            row.setPadding(16, 12, 16, 12);
            row.addView(Ui.icon(c, IconPaths.FOLDER, 18, Palette.TX), Ui.lpm(18, 18, 0, 0, 0, 10, 0));
            row.addView(Ui.text(c, d.getName(), 14, Palette.TX, false));
            row.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    openVideoDir(d);
                }
            });
            videoPickerList.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
        }
        for (final File f : vids) {
            videoPickerList.addView(videoRow(c, f), Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
        }
        if (subDirs.isEmpty() && vids.isEmpty()) {
            videoPickerList.addView(Ui.text(c, "此目录没有视频，可用「返回上级」换目录",
                    13, Palette.TX, false),
                    Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));
        }
    }

    private View videoRow(Context c, final File f) {
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(12, 8, 12, 8);
        row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));

        FrameLayout thumb = Ui.frame(c);
        thumb.setBackground(Ui.glass(10f, 0x33000000, 0x1FFFFFFF));
        thumb.addView(Ui.icon(c, IconPaths.PLAY, 20, Palette.TX),
                Ui.flGravity(20, 20, Gravity.CENTER));
        row.addView(thumb, Ui.lp(96, 54));

        TextView name = Ui.text(c, f.getName(), 13, Palette.TX, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        row.addView(name, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 14, 0, 0, 0));

        TextView size = Ui.text(c, sizeText(f.length()), 11, Palette.TX, false);
        size.setAlpha(0.5f);
        row.addView(size, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 12, 0));

        TextView mark = Ui.text(c, "点选", 13, Palette.TX, false);
        mark.setAlpha(0.6f);
        row.addView(mark);

        row.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                applyVideo(f.getAbsolutePath());
            }
        });
        return row;
    }

    /** 默认扫描：U 盘 + 车机常见目录，深度 2，最多 60 个（视频文件大，不做全盘递归）。 */
    private void startVideoScan() {
        final int token = ++scanToken;
        if (videoPickerList == null) return;
        videoPickerList.removeAllViews();
        videoPickerPath.setText("自动扫描：U 盘 + 车机");
        Context c = getContext();
        TextView loading = Ui.text(c, "正在扫描视频…", 13, Palette.TX, false);
        loading.setAlpha(0.7f);
        videoPickerList.addView(loading, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));

        new Thread(new Runnable() {
            public void run() {
                final List<File> found = scanVideos();
                main.post(new Runnable() {
                    public void run() {
                        if (token != scanToken || videoPickerList == null) return;
                        Context cc = getContext();
                        videoPickerList.removeAllViews();
                        if (found.isEmpty()) {
                            TextView t = Ui.text(cc, "没找到视频。插上 U 盘后点上面的「U 盘」，"
                                    + "或把视频放到车机的「下载 / 相册 / 视频」里。", 13, Palette.TX, false);
                            t.setAlpha(0.6f);
                            t.setLineSpacing(0, 1.5f);
                            videoPickerList.addView(t, Ui.lpm(LayoutParams.MATCH_PARENT,
                                    LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));
                            return;
                        }
                        if (videoPickerPath != null) {
                            videoPickerPath.setText("找到 " + found.size() + " 个视频");
                        }
                        for (File f : found) {
                            videoPickerList.addView(videoRow(cc, f), Ui.lpm(LayoutParams.MATCH_PARENT,
                                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
                        }
                    }
                });
            }
        }, "wp-vscan").start();
    }

    private List<File> scanVideos() {
        final List<File> out = new ArrayList<File>();
        /* 去重：同一段视频会同时被「/sdcard/Movies」和「/sdcard」扫到，
         * 列表里出现两条一模一样的行，用户会以为是两个文件。 */
        final Set<String> seen = new HashSet<String>();
        String[] roots = {udiskRoot(), "/sdcard/Download", "/sdcard/Movies",
                "/sdcard/Pictures", "/sdcard/DCIM", "/sdcard"};
        for (String r : roots) {
            if (r == null) continue;
            scanVideoDir(new File(r), 0, out, seen);
            if (out.size() >= 60) break;
        }
        java.util.Collections.sort(out, new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return out;
    }

    private void scanVideoDir(File dir, int depth, List<File> out, Set<String> seen) {
        if (dir == null || depth > 2 || out.size() >= 60) return;
        File[] fs;
        try {
            fs = dir.listFiles();
        } catch (Throwable t) {
            return;
        }
        if (fs == null) return;
        for (File f : fs) {
            if (out.size() >= 60) return;
            if (f.getName().startsWith(".")) continue;
            if (isVideoFile(f)) {
                if (f.length() > 0 && f.length() <= WallpaperStore.MAX_VIDEO_BYTES
                        && seen.add(f.getAbsolutePath())) {
                    out.add(f);
                }
            }
        }
        for (File f : fs) {
            if (f.isDirectory() && !f.getName().startsWith(".")) {
                scanVideoDir(f, depth + 1, out, seen);
            }
        }
    }

    /** 校验 → 复制进车机存储 → 启用。全过程在后台线程，失败原因原样报给用户。 */
    private void applyVideo(final String src) {
        final Context app = getContext().getApplicationContext();
        if (listener != null) listener.toast("正在校验并导入…");
        new Thread(new Runnable() {
            public void run() {
                /* 实况图 JPG：取同目录配套动态文件作为动态壁纸；找不到配套文件则提示。 */
                String videoSrc = src;
                if (WallpaperStore.isImageFileExt(src)) {
                    File companion = WallpaperStore.findLivePhotoCompanion(new File(src));
                    if (companion == null) {
                        main.post(new Runnable() {
                            public void run() {
                                if (listener != null) {
                                    listener.toast("未找到与该实况图配套的动态文件");
                                }
                            }
                        });
                        return;
                    }
                    videoSrc = companion.getAbsolutePath();
                }
                String reason = WallpaperStore.probeVideo(videoSrc);
                String local = null;
                if (reason == null) local = WallpaperStore.importVideo(app, videoSrc);
                final String fLocal = local;
                final String fReason = reason;
                main.post(new Runnable() {
                    public void run() {
                        if (fLocal == null) {
                            Log.w("WP", "video import rejected: " + fReason + " src=" + src);
                            if (listener != null) {
                                listener.toast(fReason != null ? ("不能用：" + fReason)
                                        : "导入失败：视频没能写进车机存储");
                            }
                            return;
                        }
                        Log.i("WP", "video imported ok: " + fLocal);
                        prefs.setVideoWallpaper(fLocal);
                        prefs.setVideoWallpaperOn(true);
                        if (videoPicker != null) videoPicker.setVisibility(GONE);
                        rebuild();
                        if (listener != null) {
                            listener.onWallpaperChanged();
                            listener.toast("动态壁纸已启用");
                        }
                    }
                });
            }
        }, "wp-vimport").start();
    }

    /** 槽位当前状态文字。 */
    private String slotLabel(boolean night) {
        String img = prefs.getWallpaperImage(night);
        if (img != null && img.length() > 0) {
            return new File(img).getName();
        }
        return "预设 · " + WallpaperView.NAMES[prefs.getWallpaperPreset(night)];
    }

    /* ---------- 预设槽 ---------- */

    private void fillPresets(LinearLayout row, int[] presets, final boolean night) {
        Context c = getContext();
        row.removeAllViews();
        final int currentPreset = prefs.getWallpaperPreset(night);
        final String currentImage = prefs.getWallpaperImage(night);
        final boolean imageActive = currentImage != null && currentImage.length() > 0;

        for (int i = 0; i < presets.length; i++) {
            final int preset = presets[i];
            boolean cur = !imageActive && currentPreset == preset;

            FrameLayout box = Ui.frame(c);
            box.setBackground(Ui.glass(14f, 0x33000000, cur ? Palette.ACC : 0x1AFFFFFF));
            WallpaperView wv = new WallpaperView(c);
            wv.setPreset(preset);
            box.addView(wv, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            TextView tag = Ui.text(c, WallpaperView.NAMES[preset], 11, Palette.TX, false);
            tag.setBackground(Ui.glass(7f, 0x8C000000, 0));
            tag.setPadding(10, 3, 10, 3);
            box.addView(tag, Ui.flpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                    Gravity.START | Gravity.TOP, 10, 8, 0, 0));
            if (cur) {
                TextView curTag = Ui.text(c, "当前", 11, Palette.TX, true);
                curTag.setBackground(Ui.glass(7f, 0xCC4DA3FF, 0));
                curTag.setPadding(10, 3, 10, 3);
                box.addView(curTag, Ui.flpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                        Gravity.END | Gravity.TOP, 0, 8, 10, 0));
            }
            box.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    prefs.setWallpaperPreset(night, preset);
                    prefs.clearWallpaperImage(night);
                    prefs.setVideoWallpaperOn(false);   // v1.0.3：选了静态就停掉动态壁纸
                    rebuild();
                    if (listener != null) {
                        listener.onWallpaperChanged();
                        listener.toast((night ? "夜间" : "昼间") + "壁纸已设为「"
                                + WallpaperView.NAMES[preset] + "」");
                    }
                }
            });
            row.addView(box, Ui.lpm(300, 169, 0, i == 0 ? 0 : 18, 0, 0, 0));
        }
    }

    /** 每槽独立的「恢复默认」。 */
    private View resetBtn(Context c, final boolean night) {
        TextView t = Ui.text(c, "恢复默认", 11, Palette.TX, false);
        t.setBackground(Ui.glass(999f, 0xCC3A4450, 0));
        t.setPadding(12, 4, 12, 4);
        t.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                long now = SystemClock.elapsedRealtime();
                if (now - lastSlotResetAt < 3000) {   // 3 秒防抖
                    if (listener != null) listener.toast("刚操作过，稍等一下");
                    return;
                }
                lastSlotResetAt = now;
                prefs.setWallpaperPreset(night, night ? WallpaperView.NIGHT_DEEP : WallpaperView.DAY_SUNSET);
                prefs.clearWallpaperImage(night);
                prefs.setVideoWallpaperOn(false);   // v1.0.3
                rebuild();
                if (listener != null) {
                    listener.onWallpaperChanged();
                    listener.toast((night ? "夜间" : "昼间") + "壁纸已恢复默认");
                }
            }
        });
        return t;
    }

    /* ---------- 我的图片 ---------- */

    private void fillMine() {
        Context c = getContext();
        mineGrid.removeAllViews();
        ArrayList<String> list = prefs.getWallpaperList();

        if (list.isEmpty()) {
            TextView empty = Ui.text(c, "还没有导入图片。点「添加壁纸」从车机或 U 盘选。",
                    12, Palette.TX, false);
            empty.setAlpha(0.45f);
            empty.setLineSpacing(0, 1.6f);
            mineGrid.addView(empty, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            return;
        }

        final int cols = 4;   // v2.7.2：5→4 列，格子变大、比例接近 16:9
        for (int i = 0; i < list.size(); i += cols) {
            LinearLayout row = Ui.row(c);
            for (int j = 0; j < cols; j++) {
                int idx = i + j;
                if (idx < list.size()) {
                    row.addView(imageCell(c, list.get(idx)),
                            Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, j == 0 ? 0 : 10, 0, 0, 0));
                } else {
                    row.addView(Ui.spacer(c), Ui.lpm(0, 1, 1f, j == 0 ? 0 : 10, 0, 0, 0));
                }
            }
            mineGrid.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                    0, 0, i == 0 ? 0 : 10, 0, 0));
        }
    }

    private View imageCell(Context c, final String path) {
        FrameLayout box = Ui.frame(c);
        box.setBackground(Ui.glass(14f, 0x14203040, 0x1AFFFFFF));

        LinearLayout col = Ui.col(c);
        col.setGravity(Gravity.CENTER);
        box.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        loadThumb(iv, path);
        col.addView(iv, Ui.lp(LayoutParams.MATCH_PARENT, 165));

        boolean isDay = path.equals(prefs.getWallpaperImage(false));
        boolean isNight = path.equals(prefs.getWallpaperImage(true));
        String name = new File(path).getName();
        TextView n = Ui.text(c, name, 11, Palette.TX, false);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        n.setGravity(Gravity.CENTER);
        n.setAlpha(0.7f);
        col.addView(n, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 4, 6, 4, 4));

        if (isDay || isNight) {
            // 角标做成浮层（左上角），不进列流——否则一设壁纸整行就被撑高，
            // 下面几行跟着跳，删除角标会挪位（2026-10-14 实测踩到过）。
            TextView badge = Ui.text(c, isDay && isNight ? "昼/夜使用中" : (isDay ? "昼间使用中" : "夜间使用中"),
                    10, Palette.TX, true);
            badge.setBackground(Ui.glass(999f, isDay ? 0xCCFF9F43 : 0xCC5B7CFF, 0));
            badge.setPadding(8, 2, 8, 2);
            badge.setGravity(Gravity.CENTER);
            box.addView(badge, Ui.flpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                    Gravity.START | Gravity.TOP, 6, 6, 0, 0));
        }

        box.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                applyImage(path, false);
            }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                applyImage(path, true);
                return true;
            }
        });

        /* 删除角标（v1.6.0，用户要求）：点=设昼间、长按=设夜间，两个手势都被占了，
         * 所以删除做成右上角的小按钮，点了先弹确认，不直接删。 */
        FrameLayout del = Ui.frame(c);
        del.setBackground(Ui.oval(0xB3000000, 0x40FFFFFF));
        del.addView(Ui.icon(c, IconPaths.CROSS, 13, Palette.TX),
                Ui.flGravity(13, 13, Gravity.CENTER));
        del.setContentDescription("删除 " + name);
        del.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                confirmDelete(path);
            }
        });
        box.addView(del, Ui.flpm(28, 28, Gravity.END | Gravity.TOP, 0, 6, 6, 0));
        return box;
    }

    /* ---------- 删除壁纸 ---------- */

    private View deleteOverlay;

    /** 删除确认浮层（内嵌 View，不用 PopupWindow / 系统 Dialog——车机 ROM 上会渲染成黑块）。 */
    private void confirmDelete(final String path) {
        dismissDeleteOverlay();
        Context c = getContext();

        final FrameLayout scrim = Ui.frame(c);
        scrim.setBackgroundColor(0x99000000);
        scrim.setClickable(true);

        LinearLayout panel = Ui.col(c);
        panel.setBackground(Ui.glass(20f, 0xF20D1018, 0x28FFFFFF));
        panel.setPadding(30, 24, 30, 24);
        panel.setGravity(Gravity.CENTER);
        /* 面板按 wrap 会被最宽的文字行收窄，导致双按钮排不下、第二个被压成 0 宽；
         * 给足双按钮并排的最小宽度。 */
        panel.setMinimumWidth(300);

        panel.addView(Ui.text(c, "删除这张壁纸？", 17, Palette.TX, true));

        TextView nm = Ui.text(c, new File(path).getName(), 12, Palette.TX, false);
        nm.setAlpha(0.55f);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        nm.setGravity(Gravity.CENTER);
        nm.setMaxWidth(360);
        panel.addView(nm, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 6, 0, 0));

        boolean inUse = path.equals(prefs.getWallpaperImage(false))
                || path.equals(prefs.getWallpaperImage(true));
        boolean ours = WallpaperStore.isManaged(c, path);
        String note = inUse
                ? "正在用作昼间/夜间壁纸，删除后该槽位恢复预设。"
                : (ours ? "文件会从车机存储里删掉。" : "只从列表里移除，U 盘上的原文件不动。");
        TextView hint = Ui.text(c, note, 11, Palette.TX, false);
        hint.setAlpha(0.5f);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(0, 1.5f);
        panel.addView(hint, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));

        LinearLayout btns = Ui.row(c);
        btns.setGravity(Gravity.CENTER);
        btns.addView(confirmBtn(c, "取消", 0xE53A4450, 0xFFFFFFFF, new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
            }
        }), Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 12, 0));
        btns.addView(confirmBtn(c, "删除", 0xE5B3261E, 0xFFFFFFFF, new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
                deleteImage(path);
            }
        }), Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, 0));
        panel.addView(btns);

        scrim.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
            }
        });
        scrim.addView(panel, Ui.flGravity(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        addView(scrim, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        deleteOverlay = scrim;
    }

    /**
     * 确认弹窗按钮：直接用 TextView 当按钮（和壁纸模式 chips 同一套写法）。
     * 原先 LinearLayout 套 TextView，在这台车机 ROM 上第二个按钮会被量成 0 宽、
     * 文字被挤没，去掉嵌套层后文字按内容宽度正常排布。
     */
    private static TextView confirmBtn(Context c, String label, int fill, int fg,
                                        OnClickListener l) {
        TextView t = Ui.text(c, label, 16, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.glass(20f, fill, 0x33FFFFFF));
        t.setPadding(26, 12, 26, 12);
        t.setMinimumWidth(96);
        t.setOnClickListener(l);
        return t;
    }

    private void dismissDeleteOverlay() {
        if (deleteOverlay == null) return;
        ViewGroup p = (ViewGroup) deleteOverlay.getParent();
        if (p != null) p.removeView(deleteOverlay);
        deleteOverlay = null;
    }

    /** 真删：列表 + 昼夜槽 + 缩略图缓存 + 文件（只删托管目录里的）。 */
    private void deleteImage(String path) {
        if (prefs == null) return;

        ArrayList<String> list = prefs.getWallpaperList();
        boolean removed = list.remove(path);
        if (removed) prefs.setWallpaperList(list);

        boolean slotCleared = false;
        if (path.equals(prefs.getWallpaperImage(false))) {
            prefs.clearWallpaperImage(false);
            slotCleared = true;
        }
        if (path.equals(prefs.getWallpaperImage(true))) {
            prefs.clearWallpaperImage(true);
            slotCleared = true;
        }

        THUMB_CACHE.remove(path);
        boolean fileGone = WallpaperStore.delete(getContext(), path);
        rebuild();

        if (listener != null) {
            if (slotCleared) listener.onWallpaperChanged();   // 槽位空了，壁纸要重刷
            if (fileGone) {
                listener.toast("已删除" + (slotCleared ? "，该槽位已恢复预设" : ""));
            } else {
                listener.toast("已从列表移除（原文件不在车机存储里）");
            }
        }
    }

    /* ---------- 删除已导入的视频（v1.0.3，用户要求） ---------- */

    /** 视频卡删除确认：卡片上「点=切换」已占用手势，所以删除做成长按。 */
    private void confirmDeleteVideo(final File f) {
        if (prefs == null || f == null) return;
        dismissDeleteOverlay();
        Context c = getContext();
        final String path = f.getAbsolutePath();

        final FrameLayout scrim = Ui.frame(c);
        scrim.setBackgroundColor(0x99000000);
        scrim.setClickable(true);

        LinearLayout panel = Ui.col(c);
        panel.setBackground(Ui.glass(20f, 0xF20D1018, 0x28FFFFFF));
        panel.setPadding(30, 24, 30, 24);
        panel.setGravity(Gravity.CENTER);
        /* 面板按 wrap 会被最宽的文字行收窄，导致双按钮排不下、第二个被压成 0 宽；
         * 给足双按钮并排的最小宽度。 */
        panel.setMinimumWidth(300);

        panel.addView(Ui.text(c, "删除这个视频？", 17, Palette.TX, true));

        TextView nm = Ui.text(c, f.getName(), 12, Palette.TX, false);
        nm.setAlpha(0.55f);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        nm.setGravity(Gravity.CENTER);
        nm.setMaxWidth(360);
        panel.addView(nm, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 6, 0, 0));

        boolean inUse = prefs.isVideoWallpaperOn() && path.equals(prefs.getVideoWallpaper());
        boolean ours = WallpaperStore.isManaged(c, path);
        String note = inUse
                ? "正在用作动态壁纸，删除后先退回静态壁纸。"
                : (ours ? "文件会从车机存储里删掉。" : "只从列表里移除，U 盘上的原文件不动。");
        TextView hint = Ui.text(c, note, 11, Palette.TX, false);
        hint.setAlpha(0.5f);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(0, 1.5f);
        panel.addView(hint, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));

        LinearLayout btns = Ui.row(c);
        btns.setGravity(Gravity.CENTER);
        btns.addView(confirmBtn(c, "取消", 0xE53A4450, 0xFFFFFFFF, new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
            }
        }), Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 12, 0));
        btns.addView(confirmBtn(c, "删除", 0xE5B3261E, 0xFFFFFFFF, new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
                deleteVideo(path);
            }
        }), Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 12, 0, 0, 0));
        panel.addView(btns);

        scrim.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                dismissDeleteOverlay();
            }
        });
        scrim.addView(panel, Ui.flGravity(LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        addView(scrim, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        deleteOverlay = scrim;
    }

    /** 真删视频：先解绑动态壁纸（否则播放器拿着空路径会反复报错），再删托管目录里的文件。 */
    private void deleteVideo(String path) {
        if (prefs == null) return;
        boolean wasOn = prefs.isVideoWallpaperOn() && path.equals(prefs.getVideoWallpaper());
        boolean wasCurrent = path.equals(prefs.getVideoWallpaper());
        if (wasOn) {
            prefs.setVideoWallpaperOn(false);
            prefs.setVideoWallpaper("");
        } else if (wasCurrent) {
            prefs.setVideoWallpaper("");
        }
        boolean gone = WallpaperStore.delete(getContext(), path);
        rebuild();
        if (listener != null) {
            if (wasOn) listener.onWallpaperChanged();   // 壁纸要立刻退回静态
            listener.toast(gone
                    ? ("已删除" + (wasOn ? "，已退回静态壁纸" : ""))
                    : "已从列表移除（原文件不在车机存储里）");
        }
    }

    private void applyImage(String path, boolean night) {
        String local = toLocal(path);
        if (local == null) {
            if (listener != null) listener.toast("设置失败：图片无法读取");
            return;
        }
        prefs.setWallpaperImage(night, local);
        prefs.setVideoWallpaperOn(false);   // v1.0.3：设静态图片就停掉动态壁纸
        rebuild();
        if (listener != null) {
            listener.onWallpaperChanged();
            listener.toast((night ? "夜间" : "昼间") + "壁纸已设置");
        }
    }

    /* ================= 缩略图 ================= */

    private void loadThumb(final ImageView iv, final String path) {
        final String key = path == null ? "" : path;
        Bitmap cached = THUMB_CACHE.get(key);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }
        THUMB_POOL.execute(new Runnable() {
            public void run() {
                final Bitmap b = decode(path, 200);
                if (b == null) return;
                THUMB_CACHE.put(key, b);
                main.post(new Runnable() {
                    public void run() {
                        iv.setImageBitmap(b);
                    }
                });
            }
        });
    }

    /** 按目标宽度算 inSampleSize（比固定倍数省内存）。 */
    static Bitmap decode(String path, int maxW) {
        if (path == null || path.length() == 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0) return null;
            int s = 1;
            while (o.outWidth / (s * 2) >= maxW) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            return BitmapFactory.decodeFile(path, o2);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 拷进应用私有目录；已在本地或失败返回相应结果。 */
    private String toLocal(String src) {
        if (src == null || src.length() == 0) return null;
        if (WallpaperStore.isManaged(getContext(), src)) return src;
        return WallpaperStore.importImage(getContext(), src, "pick");
    }

    /* ================= 旧路径迁移 ================= */

    /** @return true 表示有路径被迁回（需要重载界面）。跑在后台线程。 */
    private boolean migrateLegacy(Context ctx) {
        try {
            ArrayList<String> list = prefs.getWallpaperList();
            boolean changed = false;
            for (int i = 0; i < list.size(); i++) {
                String p = list.get(i);
                if (WallpaperStore.isManaged(ctx, p)) continue;
                if (!WallpaperStore.isRemovable(p)) continue;
                String np = WallpaperStore.rescue(ctx, p);
                if (np != null && !np.equals(p)) {
                    list.set(i, np);
                    changed = true;
                }
            }
            if (changed) prefs.setWallpaperList(list);

            String day = prefs.getWallpaperImage(false);
            String night = prefs.getWallpaperImage(true);
            boolean slotChanged = false;
            if (day != null && day.length() > 0 && !WallpaperStore.isManaged(ctx, day)
                    && WallpaperStore.isRemovable(day)) {
                String np = WallpaperStore.rescue(ctx, day);
                if (np != null) {
                    prefs.setWallpaperImage(false, np);
                    slotChanged = true;
                }
            }
            if (night != null && night.length() > 0 && !WallpaperStore.isManaged(ctx, night)
                    && WallpaperStore.isRemovable(night)) {
                String np = WallpaperStore.rescue(ctx, night);
                if (np != null) {
                    prefs.setWallpaperImage(true, np);
                    slotChanged = true;
                }
            }
            return changed || slotChanged;
        } catch (Throwable ignored) {
        }
        return false;
    }

    /* ================= 文件选择器（逐层浏览，不自动递归扫描） ================= */

    private void showPicker() {
        Context c = getContext();
        if (picker != null) {
            picker.setVisibility(VISIBLE);
            return;
        }
        picker = Ui.frame(c);
        picker.setBackgroundColor(0xF2080B12);
        // 底部多留出常驻 Dock 的高度，否则"加入壁纸列表"按钮会被 Dock 压住
        // v2.4.4：顶部原来只留 28，而顶栏常驻高 60 → "返回上级 / 路径"那行被顶栏压住。
        // 现在顶部留 60 + 20，和二级页正文对齐。
        picker.setPadding(28, 80, 28, 28 + DOCK_SPACE);

        LinearLayout col = Ui.col(c);
        picker.addView(col, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        /* 头部：返回上级 / 路径 / 关闭 */
        LinearLayout head = Ui.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView up = Ui.text(c, "返回上级", 14, Palette.TX, false);
        up.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        up.setPadding(14, 8, 14, 8);
        up.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                File parent = pickerDir == null ? null : pickerDir.getParentFile();
                if (parent != null && parent.canRead()) openDir(parent);
            }
        });
        head.addView(up);

        pickerPath = Ui.text(c, "", 15, Palette.TX, true);
        pickerPath.setSingleLine(true);
        pickerPath.setEllipsize(android.text.TextUtils.TruncateAt.START);
        head.addView(pickerPath, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 16, 0, 0, 0));

        TextView close = Ui.text(c, "关闭", 14, Palette.TX, false);
        close.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x28FFFFFF));
        close.setPadding(14, 8, 14, 8);
        close.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                picker.setVisibility(GONE);
            }
        });
        head.addView(close);
        col.addView(head, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        /* 快捷目录 */
        LinearLayout quick = Ui.row(c);
        /* v1.9.24：默认入口——自动扫描 U 盘和车机上的合格壁纸 */
        TextView scan = Ui.text(c, "自动扫描 U 盘/车机", 12, Palette.TX, true);
        scan.setBackground(Ui.glass(999f, 0x334DA3FF, Palette.ACC));
        scan.setPadding(14, 7, 14, 7);
        scan.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                startAutoScan();
            }
        });
        quick.addView(scan, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        String[][] shortcuts = {
                {"相册", "/sdcard/Pictures"},
                {"相机", "/sdcard/DCIM"},
                {"下载", "/sdcard/Download"},
                {"存储根目录", "/sdcard"},
                {"U 盘", udiskRoot()},
        };
        for (String[] s : shortcuts) {
            if (s[1] == null || !new File(s[1]).isDirectory()) continue;
            final String dir = s[1];
            TextView t = Ui.text(c, s[0], 12, Palette.TX, false);
            t.setBackground(Ui.glass(999f, 0x14FFFFFF, 0x1AFFFFFF));
            t.setPadding(14, 7, 14, 7);
            t.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    openDir(new File(dir));
                }
            });
            quick.addView(t, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 0, 10, 0));
        }
        col.addView(quick, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));

        /* 文件列表 */
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        pickerList = Ui.col(c);
        /* v2.7.2（P1-10）：底部留白，否则最后一排缩略图被底部操作条压住。 */
        pickerList.setPadding(0, 0, 0, 26);
        sv.addView(pickerList, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        col.addView(sv, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 0, 0, 0));

        /* 底部：计数 + 导入 */
        LinearLayout foot = Ui.row(c);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        pickedCount = Ui.text(c, "已选 0 张", 14, Palette.TX, true);
        foot.addView(pickedCount, Ui.lp(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView confirm = Ui.text(c, "加入壁纸列表", 15, Palette.TX, true);
        confirm.setBackground(Ui.glass(13f, 0x3D4DA3FF, Palette.ACC));
        confirm.setPadding(24, 11, 24, 11);
        confirm.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                confirmPick();
            }
        });
        foot.addView(confirm);
        col.addView(foot, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0));

        addView(picker, new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        File start = new File("/sdcard/Pictures");
        if (!start.isDirectory()) start = new File("/sdcard");
        /* v1.9.24：打开选择器先自动扫描，图片直接铺出来；仍可用上面的目录手动浏览 */
        startAutoScan();
    }

    /** U 盘根目录（本机实测的几个常见挂载点）。 */
    static String udiskRoot() {
        String[] cands = {"/storage/udisk", "/mnt/usb", "/storage/usb0",
                "/mnt/usb_storage", "/storage/usbhost"};
        for (String p : cands) {
            if (new File(p).isDirectory()) return p;
        }
        return null;
    }

    private void openDir(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        scanToken++;   // 切到手动目录：作废还在跑的扫描结果
        pickerDir = dir;
        pickerPath.setText(dir.getAbsolutePath());
        pickerList.removeAllViews();
        Context c = getContext();

        File[] fs = dir.listFiles();
        if (fs == null) {
            pickerList.addView(Ui.text(c, "无法读取该目录", 13, Palette.TX, false),
                    Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 20, 0, 0));
            return;
        }

        List<File> dirs = new ArrayList<File>();
        List<File> imgs = new ArrayList<File>();
        int shown = 0;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                dirs.add(f);
            } else if (isImage(n)) {
                if (shown < 300) {   // 单目录最多列 300 张
                    imgs.add(f);
                    shown++;
                }
            }
        }
        Comparator<File> byName = new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        };
        Collections.sort(dirs, byName);
        Collections.sort(imgs, byName);

        if (dirs.isEmpty() && imgs.isEmpty()) {
            pickerList.addView(Ui.text(c, "此目录没有图片，可用「返回上级」换目录",
                    13, Palette.TX, false),
                    Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 0, 0, 20, 0, 0));
            return;
        }

        for (final File d : dirs) {
            LinearLayout row = Ui.row(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));
            row.setPadding(16, 12, 16, 12);
            row.addView(Ui.icon(c, IconPaths.FOLDER, 18, Palette.TX), Ui.lpm(18, 18, 0, 0, 0, 10, 0));
            row.addView(Ui.text(c, d.getName(), 14, Palette.TX, false));
            row.setOnClickListener(new OnClickListener() {
                public void onClick(View v) {
                    openDir(d);
                }
            });
            pickerList.addView(row, Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
        }
        for (final File f : imgs) {
            pickerList.addView(imgRow(c, f), Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 0, 6, 0));
        }
    }

    private View imgRow(Context c, final File f) {
        final String path = f.getAbsolutePath();
        final LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(12, 8, 12, 8);
        row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));

        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(0x22000000);
        loadThumb(iv, path);
        row.addView(iv, Ui.lp(96, 54));

        TextView name = Ui.text(c, f.getName(), 13, Palette.TX, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        row.addView(name, Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, 14, 0, 0, 0));

        final TextView mark = Ui.text(c, "点选", 13, Palette.TX, false);
        mark.setAlpha(0.6f);
        row.addView(mark);

        row.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (picked.contains(path)) {
                    picked.remove(path);
                    row.setBackground(Ui.glass(12f, 0x0FFFFFFF, 0x14FFFFFF));
                    mark.setText("点选");
                    mark.setAlpha(0.6f);
                } else {
                    picked.add(path);
                    row.setBackground(Ui.glass(12f, 0x552E6BF0, Palette.ACC));
                    mark.setText("已选");
                    mark.setAlpha(1f);
                }
                pickedCount.setText("已选 " + picked.size() + " 张");
            }
        });
        return row;
    }

    private void confirmPick() {
        if (picked.isEmpty()) {
            if (listener != null) listener.toast("还没选图片");
            return;
        }
        final Context app = getContext().getApplicationContext();
        final List<String> batch = new ArrayList<String>(picked);
        picked.clear();
        pickedCount.setText("已选 0 张");
        if (listener != null) listener.toast("正在导入 " + batch.size() + " 张…");

        new Thread(new Runnable() {
            public void run() {
                final ArrayList<String> list = prefs.getWallpaperList();
                int added = 0, failed = 0;
                for (String src : batch) {
                    String local = WallpaperStore.isManaged(app, src)
                            ? src : WallpaperStore.importImage(app, src, "pick");
                    if (local == null) {
                        failed++;
                        continue;
                    }
                    if (!list.contains(local)) {
                        list.add(local);
                        added++;
                    }
                }
                if (added > 0) prefs.setWallpaperList(list);
                final int fAdded = added, fFailed = failed;
                main.post(new Runnable() {
                    public void run() {
                        rebuild();
                        if (listener == null) return;
                        if (fAdded > 0 && fFailed > 0) {
                            listener.toast("已导入 " + fAdded + " 张，" + fFailed + " 张失败");
                        } else if (fAdded > 0) {
                            listener.toast("已导入 " + fAdded + " 张（存车机，拔 U 盘不影响）");
                        } else if (fFailed > 0) {
                            listener.toast("导入失败：" + fFailed + " 张无法写入车机存储");
                        } else {
                            listener.toast("这些图片已在列表中");
                        }
                    }
                });
            }
        }, "wp-import").start();
    }

    /* ==================== v1.9.24 自动扫描 U 盘 / 车机 ==================== */

    /** 打开选择器时默认执行：后台扫描，找到的合格壁纸直接铺成网格。 */
    private void startAutoScan() {
        final int token = ++scanToken;
        pickerDir = null;
        if (pickerPath != null) pickerPath.setText("自动扫描：U 盘 + 车机");
        if (pickerList == null) return;
        pickerList.removeAllViews();
        Context c = getContext();
        TextView loading = Ui.text(c, "正在扫描 U 盘和车机上的壁纸…", 13, Palette.TX, false);
        loading.setAlpha(0.7f);
        pickerList.addView(loading, Ui.lpm(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));

        new Thread(new Runnable() {
            public void run() {
                final List<ScanItem> found = scanWallpapers();
                main.post(new Runnable() {
                    public void run() {
                        if (token != scanToken || picker == null) return;
                        showScanResults(found);
                    }
                });
            }
        }, "wp-scan").start();
    }

    private void showScanResults(List<ScanItem> found) {
        if (pickerList == null) return;
        pickerList.removeAllViews();
        Context c = getContext();
        if (found.isEmpty()) {
            pickerPath.setText("自动扫描：没有找到符合要求的图片");
            TextView t = Ui.text(c,
                    "没有找到符合要求的图片。\n要求：横屏、分辨率 ≥ 1280×720；支持 jpg / png / bmp / webp。\n"
                            + "也可以点上面的「相册 / 下载 / U 盘」手动浏览。",
                    13, Palette.TX, false);
            t.setAlpha(0.7f);
            t.setLineSpacing(0, 1.6f);
            pickerList.addView(t, Ui.lpm(LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT, 0, 0, 18, 0, 0));
            return;
        }
        pickerPath.setText("扫描到 " + found.size() + " 张 · 点选后加入");

        int perRow = 4;
        for (int i = 0; i < found.size(); i += perRow) {
            LinearLayout row = Ui.row(c);
            for (int j = 0; j < perRow; j++) {
                int k = i + j;
                if (k < found.size()) {
                    row.addView(scanCell(c, found.get(k)),
                            Ui.lpm(0, LayoutParams.WRAP_CONTENT, 1f, j == 0 ? 0 : 10, 0, 0, 10));
                } else {
                    row.addView(Ui.spacer(c),
                            Ui.lpm(0, 1, 1f, j == 0 ? 0 : 10, 0, 0, 10));
                }
            }
            pickerList.addView(row, Ui.lp(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
    }

    /** 扫描结果的一格：缩略图 + 文件名 + 分辨率/来源，点一下选中。 */
    private View scanCell(Context c, final ScanItem item) {
        final String path = item.file.getAbsolutePath();
        final LinearLayout cell = Ui.col(c);
        cell.setPadding(8, 8, 8, 8);

        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(0x22000000);
        loadThumb(iv, path);
        cell.addView(iv, Ui.lp(LayoutParams.MATCH_PARENT, 150));

        TextView name = Ui.text(c, item.file.getName(), 11, Palette.TX, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        cell.addView(name, Ui.lpm(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT,
                0, 0, 6, 0, 0));

        final TextView meta = Ui.text(c, "", 9, Palette.TX, false);
        cell.addView(meta);

        final boolean[] sel = {picked.contains(path)};
        final Runnable paint = new Runnable() {
            public void run() {
                cell.setBackground(Ui.glass(14f,
                        sel[0] ? 0x552E6BF0 : 0x0FFFFFFF,
                        sel[0] ? Palette.ACC : 0x14FFFFFF));
                meta.setText(sel[0]
                        ? "已选 · " + item.w + "×" + item.h
                        : item.w + "×" + item.h + " · " + (item.usb ? "U 盘" : "车机"));
                meta.setAlpha(sel[0] ? 1f : 0.55f);
            }
        };
        paint.run();

        cell.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (picked.contains(path)) picked.remove(path);
                else picked.add(path);
                sel[0] = picked.contains(path);
                paint.run();
                if (pickedCount != null) pickedCount.setText("已选 " + picked.size() + " 张");
            }
        });
        return cell;
    }

    /** 扫描 U 盘 + 车机常见目录，返回符合壁纸要求的图片（去重、限量）。 */
    private List<ScanItem> scanWallpapers() {
        LinkedHashMap<String, ScanItem> out = new LinkedHashMap<String, ScanItem>();
        Set<String> seen = new HashSet<String>();
        String usb = udiskRoot();

        ArrayList<String> roots = new ArrayList<String>();
        ArrayList<Integer> depths = new ArrayList<Integer>();
        if (usb != null) {
            roots.add(usb);
            depths.add(4);
        }
        String[] carDirs = {"/sdcard/Pictures", "/sdcard/DCIM", "/sdcard/Download",
                "/sdcard/Images", "/sdcard/壁纸", "/sdcard/wallpaper"};
        for (String p : carDirs) {
            if (new File(p).isDirectory() && !roots.contains(p)) {
                roots.add(p);
                depths.add(4);
            }
        }
        if (new File("/sdcard").isDirectory() && !roots.contains("/sdcard")) {
            roots.add("/sdcard");
            depths.add(2);   // 根目录只浅扫两层，避免把整个存储翻一遍
        }

        int visited = 0;
        for (int i = 0; i < roots.size() && out.size() < SCAN_MAX_RESULTS; i++) {
            visited = walk(new File(roots.get(i)), 0, depths.get(i), out, seen, usb, visited);
            if (visited >= SCAN_MAX_VISITED) break;
        }
        return new ArrayList<ScanItem>(out.values());
    }

    private int walk(File dir, int depth, int maxDepth,
                     LinkedHashMap<String, ScanItem> out, Set<String> seen,
                     String usb, int visitedCount) {
        if (dir == null || !dir.isDirectory() || depth > maxDepth
                || visitedCount >= SCAN_MAX_VISITED || out.size() >= SCAN_MAX_RESULTS) {
            return visitedCount;
        }
        File[] fs;
        try {
            fs = dir.listFiles();
        } catch (Throwable t) {
            return visitedCount;
        }
        if (fs == null) return visitedCount;

        for (File f : fs) {
            if (visitedCount >= SCAN_MAX_VISITED || out.size() >= SCAN_MAX_RESULTS) break;
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (n.equalsIgnoreCase("Android") || n.equalsIgnoreCase("LOST.DIR")
                        || n.equalsIgnoreCase("System Volume Information")
                        || n.equalsIgnoreCase("nisalog")) {
                    continue;
                }
                visitedCount = walk(f, depth + 1, maxDepth, out, seen, usb, visitedCount);
                continue;
            }
            visitedCount++;
            if (!isImage(n)) continue;

            String path;
            try {
                path = f.getCanonicalPath();
            } catch (Throwable t) {
                path = f.getAbsolutePath();
            }
            if (!seen.add(path)) continue;
            if (WallpaperStore.isManaged(getContext(), path)) continue;
            long len = f.length();
            if (len <= 0 || len > SCAN_MAX_BYTES) continue;

            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try {
                BitmapFactory.decodeFile(path, o);
            } catch (Throwable t) {
                continue;
            }
            int w = o.outWidth, h = o.outHeight;
            if (w < SCAN_MIN_W || h < SCAN_MIN_H || w < h) continue;
            boolean isUsb = usb != null && path.startsWith(usb);
            out.put(path, new ScanItem(f, w, h, isUsb));
        }
        return visitedCount;
    }

    private static boolean isImage(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
                || n.endsWith(".bmp") || n.endsWith(".webp");
    }
}
