package io.github.ybshayu.ns.data;

import android.content.Context;
import android.os.Environment;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * v3.9.3: one place for every wallpaper-path decision.
 *
 * <p>Why this class exists (real-car bug, 20261010): on this head unit the app's
 * "private external storage" ({@code getExternalFilesDir}) resolves onto the
 * USB stick, so wallpapers copied there vanished the moment the stick was
 * pulled. On top of that both old call sites swallowed every failure and
 * returned the ORIGINAL removable path, so the import looked successful while
 * nothing had been copied - the launcher then decoded a dead path and fell
 * back to the bundled default.
 *
 * <p>Rules from now on:
 * <ol>
 *   <li>Imported images live in INTERNAL storage ({@code getFilesDir()}),
 *       which no mount point, pull or power cycle can take away.</li>
 *   <li>A copy either returns a usable local path or reports failure loudly -
 *       never a silent fall back to the removable path.</li>
 *   <li>Anything still pointing at removable storage counts as stale and is
 *       migrated (or reported) instead of being treated as valid.</li>
 * </ol>
 */
public final class WallpaperStore {

    private static final String TAG = "WP";
    private static final String DIR_NAME = "wallpapers";
    private static final int BUF = 65536;

    /** v1.0.3：动态壁纸单个文件上限。车机内置存储通常只有几百 MB。 */
    public static final long MAX_VIDEO_BYTES = 150L * 1024 * 1024;
    /** 硬解上限：超过 1080p 的片子在这颗芯片上基本解不动，导入时就拒掉。 */
    private static final int MAX_VIDEO_W = 1920, MAX_VIDEO_H = 1080;

    /** 动态壁纸接受的容器扩展名（H.264/AVC 编码；编码判据见 {@link #probeVideo}）。 */
    private static final java.util.Set<String> VIDEO_EXTS = new java.util.HashSet<>(
            java.util.Arrays.asList("mp4", "m4v", "mkv", "avi", "rmvb", "flv",
                    "3gp", "3g2", "mov", "webm", "mpg", "mpeg", "ts", "m2ts", "mts"));

    /** 文件名是否属于动态壁纸接受的视频容器。 */
    public static boolean isVideoFileExt(String name) {
        if (name == null) return false;
        int dot = name.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        return VIDEO_EXTS.contains(ext);
    }

    /** 静态图片扩展名（实况图 JPG 等，用于在动态入口里识别伴生配对）。 */
    private static final java.util.Set<String> IMAGE_EXTS = new java.util.HashSet<>(
            java.util.Arrays.asList("jpg", "jpeg", "png", "bmp", "webp"));

    /** 文件名是否属于静态图片。 */
    public static boolean isImageFileExt(String name) {
        if (name == null) return false;
        int dot = name.lastIndexOf('.');
        if (dot < 0) return false;
        String ext = name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        return IMAGE_EXTS.contains(ext);
    }

    /**
     * 实况图配套动态文件：与图片同目录、同文件名前缀的视频容器（如 IMG_1234.JPG 配 IMG_1234.MOV）。
     * 找不到返回 null。
     */
    public static File findLivePhotoCompanion(File img) {
        if (img == null || !img.isFile()) return null;
        String n = img.getName();
        int dot = n.lastIndexOf('.');
        if (dot < 0) return null;
        String stem = n.substring(0, dot);
        File dir = img.getParentFile();
        if (dir == null || !dir.isDirectory()) return null;
        File[] fs;
        try {
            fs = dir.listFiles();
        } catch (Throwable t) {
            return null;
        }
        if (fs == null) return null;
        for (File f : fs) {
            if (!f.isFile() || f.equals(img)) continue;
            int d2 = f.getName().lastIndexOf('.');
            if (d2 < 0) continue;
            String st2 = f.getName().substring(0, d2);
            if (!stem.equalsIgnoreCase(st2)) continue;
            if (isVideoFileExt(f.getName())) return f;
        }
        return null;
    }

    /** Wallpaper images currently held by the launcher. */
    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), DIR_NAME);
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    /** Absolute path of the managed wallpaper directory. */
    public static String dirPath(Context c) {
        return dir(c).getAbsolutePath();
    }

    public static boolean isManaged(Context c, String path) {
        return path != null && path.length() > 0
                && path.startsWith(dirPath(c));
    }

    /** True when the path lives on a USB stick / SD card rather than the flash. */
    public static boolean isRemovable(String path) {
        if (path == null || path.length() == 0) return false;
        if (isPrimaryExternal(path)) return false;   // /sdcard/... is internal
        for (String root : removableRoots()) {
            if (path.startsWith(root)) return true;
        }
        return false;
    }

    /**
     * Every mount point that could be removable, found dynamically instead of
     * hard-coded. The old list (/storage/udisk, /mnt/usb, ...) missed whatever
     * name this unit actually assigned, so migration silently skipped those
     * entries and the wallpaper stayed dead.
     */
    public static String[] removableRoots() {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        try {
            // ExternalStorageDirectory IS the stick on this unit, so it must
            // count as removable - that is precisely why the old copy target
            // was wiped. Environment.isExternalStorageRemovable() is API 9+.
            File ext = Environment.getExternalStorageDirectory();
            if (ext != null && ext.isDirectory()) {
                String p = ext.getAbsolutePath();
                if (p.length() > 0 && !p.equals("/")) out.add(p);
            }
        } catch (Throwable ignored) {
        }
        // Known aliases kept as a safety net for odd mounts.
        String[] extra = {"/storage/udisk", "/mnt/usb", "/storage/usb0",
                "/mnt/usb_storage", "/storage/usbhost", "/mnt/media_rw",
                "/storage/0000-1111", "/storage/0000-0000"};
        for (String p : extra) {
            File f = new File(p);
            if (f.isDirectory() && !out.contains(p)) out.add(p);
        }
        String[] arr = new String[out.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
        return arr;
    }

    /** /sdcard and /storage/emulated are the internal emulated volume here. */
    private static boolean isPrimaryExternal(String p) {
        return p.startsWith("/sdcard/") || p.startsWith("/storage/emulated/")
                || p.equals("/sdcard") || p.equals("/storage/emulated");
    }

    /**
     * Copy an image into internal storage and return the local path.
     *
     * @return the local path, or null when the copy failed - the caller MUST
     *         surface that to the user instead of silently keeping the source.
     */
    public static String importImage(Context c, String src, String tag) {
        if (src == null || src.length() == 0) return null;
        try {
            File localDir = dir(c);
            if (!localDir.isDirectory() && !localDir.mkdirs()) {
                Log.w(TAG, "importImage: cannot create " + localDir);
                return null;
            }
            // Already ours - nothing to do.
            if (src.startsWith(localDir.getAbsolutePath())) return src;

            File in0 = new File(src);
            if (!in0.isFile()) {
                Log.w(TAG, "importImage: source missing " + src);
                return null;
            }
            // Refuse to import from ourselves (would double-prefix the name).
            if (in0.getParentFile() != null
                    && in0.getParentFile().equals(localDir)) return src;

            File dst = uniqueFile(localDir, src);
            copy(in0, dst);
            if (!dst.isFile() || dst.length() == 0) {
                Log.w(TAG, "importImage: copy produced nothing " + dst);
                return null;
            }
            if (tag != null) {
                Log.i(TAG, "importImage ok " + src + " -> " + dst.getAbsolutePath()
                        + " (" + dst.length() + " bytes)");
            }
            return dst.getAbsolutePath();
        } catch (Throwable t) {
            Log.w(TAG, "importImage failed " + src + ": " + t);
            return null;
        }
    }

    /**
     * Rescue an old entry that still points at removable storage. Tries the
     * recorded path first, then a filename search under the removable roots -
     * the mount point changes between boots on this unit, so the exact path
     * from last week may not exist today even though the file does.
     *
     * @return local path, or null when the image cannot be found any more.
     */
    public static String rescue(Context c, String oldPath) {
        if (oldPath == null || oldPath.length() == 0) return null;
        try {
            if (isManaged(c, oldPath)) return oldPath;
            String direct = importImage(c, oldPath, null);
            if (direct != null) return direct;

            String base = baseName(oldPath);
            if (base.length() == 0) return null;
            for (String root : removableRoots()) {
                File hit = findByName(new File(root), base, 0);
                if (hit != null) {
                    String moved = importImage(c, hit.getAbsolutePath(), null);
                    if (moved != null) return moved;
                }
            }
            Log.w(TAG, "rescue: not found " + oldPath);
            return null;
        } catch (Throwable t) {
            Log.w(TAG, "rescue failed " + oldPath + ": " + t);
            return null;
        }
    }

    private static File findByName(File dir, String name, int depth) {
        if (dir == null || !dir.isDirectory() || depth > 2) return null;
        File[] fs;
        try {
            fs = dir.listFiles();
        } catch (Throwable t) {
            return null;
        }
        if (fs == null) return null;
        for (File f : fs) {
            if (f.isFile() && f.getName().equals(name)) return f;
        }
        for (File f : fs) {
            if (f.isDirectory() && !f.getName().startsWith(".")) {
                File hit = findByName(f, name, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static File uniqueFile(File dir, String src) {
        String base = baseName(src);
        String clean = base.replaceAll("[^A-Za-z0-9._\\-\u4e00-\u9fa5]", "_");
        if (clean.length() == 0) clean = "wallpaper.jpg";
        File out = new File(dir, clean);
        if (out.isFile()) {
            String stem = clean;
            String ext = "";
            int dot = clean.lastIndexOf('.');
            if (dot > 0) {
                stem = clean.substring(0, dot);
                ext = clean.substring(dot);
            }
            out = new File(dir, stem + "_" + System.currentTimeMillis() + ext);
        }
        return out;
    }

    private static String baseName(String p) {
        int i = p.lastIndexOf('/');
        return i >= 0 ? p.substring(i + 1) : p;
    }

    /**
     * Delete a wallpaper the launcher owns.
     *
     * <p>Only files inside {@link #dir} are ever touched: if the list somehow
     * holds a path outside our own folder (an old U-disk entry that was never
     * migrated), we refuse and let the caller just drop the entry - deleting a
     * user's file from their own stick is not ours to do.
     *
     * @return true when the file is gone (or was already gone).
     */
    public static boolean delete(Context c, String path) {
        if (path == null || path.length() == 0) return false;
        if (!isManaged(c, path)) {
            Log.i(TAG, "delete refused (not ours): " + path);
            return false;
        }
        try {
            File f = new File(path);
            if (!f.isFile()) return true;
            boolean ok = f.delete();
            Log.i(TAG, "delete " + (ok ? "ok " : "failed ") + path);
            return ok;
        } catch (Throwable t) {
            Log.w(TAG, "delete failed " + path + ": " + t);
            return false;
        }
    }

    /**
     * 动态壁纸能不能用。返回 null 表示合格；否则返回**给用户看的原因**。
     *
     * <p>拦截项与理由（都写在用户点了之后弹出的提示里，不静默失败）：
     * 容器收 MP4/MKV/AVI/RMVB/FLV 等常见格式；编码只收 H.264 —— 这台 i.MX6 的硬解
     * 只保证 AVC，其它编码要靠软解，1080p 会卡死；分辨率收到 1080p、体积收到 150MB
     * 是同一套考虑（解码 + 内置存储）。
     *
     * <p>个别老容器 MediaExtractor 解析不出任何轨（trackCount 为 0）：这里不据此误杀，
     * 留到播放端 prepareAsync 判断；真解不了会由壁纸层自动退回静态壁纸。
     */
    public static String probeVideo(String src) {
        if (src == null || src.length() == 0) return "没有选中文件";
        try {
            File f = new File(src);
            if (!f.isFile()) return "文件不存在（U 盘被拔掉？）";
            if (!isVideoFileExt(src)) return "不支持的视频格式，常见：MP4/MKV/AVI/RMVB/FLV";
            if (f.length() <= 0) return "文件是空的";
            if (f.length() > MAX_VIDEO_BYTES) {
                return "文件 " + (f.length() / (1024 * 1024)) + "MB，超过 150MB 上限，请压缩后再导入";
            }
            android.media.MediaExtractor ex = new android.media.MediaExtractor();
            try {
                ex.setDataSource(src);
                int trackCount = ex.getTrackCount();
                String mime = null;
                int w = 0, h = 0;
                for (int i = 0; i < trackCount; i++) {
                    android.media.MediaFormat mf = ex.getTrackFormat(i);
                    String m = mf.getString(android.media.MediaFormat.KEY_MIME);
                    if (m != null && m.startsWith("video/")) {
                        mime = m;
                        if (mf.containsKey(android.media.MediaFormat.KEY_WIDTH)) {
                            w = mf.getInteger(android.media.MediaFormat.KEY_WIDTH);
                        }
                        if (mf.containsKey(android.media.MediaFormat.KEY_HEIGHT)) {
                            h = mf.getInteger(android.media.MediaFormat.KEY_HEIGHT);
                        }
                        break;
                    }
                }
                /* 提取器能列出轨、却一条视频轨都没有 → 才是真的缺视频轨。 */
                if (trackCount > 0 && mime == null) return "文件里没有视频轨";
                if (mime != null) {
                    if (!"video/avc".equals(mime)) {
                        return "编码是 " + mime + "，车机只支持 H.264（AVC）";
                    }
                    if (w > 0 && h > 0
                            && (long) w * h > (long) MAX_VIDEO_W * MAX_VIDEO_H) {
                        return "分辨率 " + w + "×" + h + " 超过 1080p，车机解不动";
                    }
                }
                return null;
            } finally {
                try {
                    ex.release();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            return "读取失败：" + t;
        }
    }

    /**
     * 把 MP4 复制进内部存储并返回本地路径。
     *
     * <p>和 {@link #importImage} 一样：失败返回 null，绝不把 U 盘路径当成本地路径返回
     * （拔盘后视频就没了，那种"看起来成功"的导入是 v3.9.3 修掉的老问题）。
     */
    public static String importVideo(Context c, String src) {
        if (src == null || src.length() == 0) return null;
        try {
            File localDir = dir(c);
            if (!localDir.isDirectory() && !localDir.mkdirs()) {
                Log.w(TAG, "importVideo: cannot create " + localDir);
                return null;
            }
            if (isManaged(c, src)) return src;
            File in0 = new File(src);
            if (!in0.isFile()) {
                Log.w(TAG, "importVideo: source missing " + src);
                return null;
            }
            if (in0.length() > MAX_VIDEO_BYTES) {
                Log.w(TAG, "importVideo: too big " + in0.length());
                return null;
            }
            File dst = uniqueFile(localDir, src);
            copy(in0, dst);
            if (!dst.isFile() || dst.length() != in0.length()) {
                Log.w(TAG, "importVideo: copy mismatch " + dst);
                return null;
            }
            Log.i(TAG, "importVideo ok " + src + " -> " + dst.getAbsolutePath()
                    + " (" + dst.length() + " bytes)");
            return dst.getAbsolutePath();
        } catch (Throwable t) {
            Log.w(TAG, "importVideo failed " + src + ": " + t);
            return null;
        }
    }

    /** 已导入的视频（新的在前）。壁纸页用它做"切换已导入视频"的列表。 */
    public static java.util.List<File> listVideos(Context c) {
        java.util.ArrayList<File> out = new java.util.ArrayList<File>();
        File[] fs;
        try {
            fs = dir(c).listFiles();
        } catch (Throwable t) {
            return out;
        }
        if (fs == null) return out;
        for (File f : fs) {
            if (f.isFile() && isVideoFileExt(f.getName())) out.add(f);
        }
        java.util.Collections.sort(out, new java.util.Comparator<File>() {
            public int compare(File a, File b) {
                long d = b.lastModified() - a.lastModified();
                if (d != 0) return d > 0 ? 1 : -1;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        return out;
    }

    private static void copy(File in0, File dst) throws Exception {
        InputStream in = new FileInputStream(in0);
        try {
            OutputStream out = new FileOutputStream(dst);
            try {
                byte[] buf = new byte[BUF];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }
}
