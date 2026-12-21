package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;

import java.io.File;

/**
 * MP4 动态壁纸层（v1.0.3）。
 *
 * <p>为什么用 TextureView 而不是 SurfaceView：
 * <ul>
 *   <li>SurfaceView 是独立图层，压在它上面的顶栏补黑（scrim）与玻璃卡片要靠窗口打洞，
 *       老车机 ROM 上容易留黑块；TextureView 是普通 View，z-order 和普通 View 一样可靠。</li>
 *   <li>截屏（adb screencap）能取到画面，验证/交付截图不用另想办法。</li>
 * </ul>
 *
 * <p>播放策略：循环、静音（不抢导航播报）、等比裁剪铺满（SCALE_TO_FIT_WITH_CROPPING，
 * 视频比例与 1920×1080 不一致时不留黑边）。**是否在播由宿主决定**：进内页 / 退到后台
 * 一律 {@link #pause()}，回主页再 {@link #play()}——老车机上让解码一直跑会把内页拖卡。
 */
public class VideoWallpaperView extends TextureView implements TextureView.SurfaceTextureListener {

    /** 解码失败回调：宿主必须退回静态壁纸，不能留一片黑。 */
    public interface Listener {
        void onVideoFailed(String path, String why);
    }

    private static final String TAG = "WPVID";
    /** prepareAsync 迟迟不回调就判失败：老 ROM 上 MediaPlayer 卡死是常态。 */
    private static final long PREPARE_TIMEOUT_MS = 7000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaPlayer mp;
    private Surface surface;
    private String path;
    private boolean wantPlay;      // 宿主希望播放（可见 && 在主页 && 已 resume）
    private boolean prepared;
    private Listener listener;

    private final Runnable prepareWatchdog = new Runnable() {
        public void run() {
            if (!prepared) fail("解码超时");
        }
    };

    public VideoWallpaperView(Context c) {
        super(c);
        setSurfaceTextureListener(this);
        setOpaque(true);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public String videoPath() {
        return path;
    }

    public boolean isPlayingWanted() {
        return wantPlay;
    }

    /** 换片；传 null / 空串 = 停掉并释放。同一路径重复调用不会重开解码器。 */
    public void setVideo(String p) {
        String want = (p == null || p.length() == 0) ? null : p;
        if (want != null && want.equals(path) && mp != null) return;
        stopAndRelease();
        path = want;
        if (path != null) prepareIfReady();
    }

    /** 请求播放。真正出声/出画要等 prepared 与可见都满足。 */
    public void play() {
        wantPlay = true;
        if (mp != null && prepared) {
            try {
                if (!mp.isPlaying()) mp.start();
            } catch (Throwable t) {
                fail("start: " + t);
            }
        } else if (mp == null && path != null) {
            prepareIfReady();
        }
    }

    public void pause() {
        wantPlay = false;
        if (mp != null && prepared) {
            try {
                if (mp.isPlaying()) mp.pause();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 彻底释放解码器与 Surface（换壁纸 / 退出页面 / 播放失败时调用）。 */
    public void stopAndRelease() {
        wantPlay = false;
        prepared = false;
        main.removeCallbacks(prepareWatchdog);
        if (mp != null) {
            try {
                mp.setOnPreparedListener(null);
                mp.setOnErrorListener(null);
                mp.reset();
            } catch (Throwable ignored) {
            }
            try {
                mp.release();
            } catch (Throwable ignored) {
            }
            mp = null;
        }
        if (surface != null) {
            try {
                surface.release();
            } catch (Throwable ignored) {
            }
            surface = null;
        }
    }

    /* ---------- 内部 ---------- */

    private void prepareIfReady() {
        if (path == null || mp != null) return;
        if (!isAvailable() || getSurfaceTexture() == null) return;   // 等 onSurfaceTextureAvailable
        if (!new File(path).isFile()) {
            fail("文件不存在");
            return;
        }
        try {
            surface = new Surface(getSurfaceTexture());
            mp = new MediaPlayer();
            mp.setDataSource(path);
            mp.setSurface(surface);
            mp.setLooping(true);
            mp.setVolume(0f, 0f);          // 壁纸永远静音，别抢导航播报
            try {
                mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
            } catch (Throwable ignored) {
                // API 16+ 才有；取不到就按默认拉伸，不阻断播放
            }
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                public void onPrepared(MediaPlayer m) {
                    prepared = true;
                    main.removeCallbacks(prepareWatchdog);
                    /* 部分老 ROM 在 prepare 后会把播放器音量重置回默认，这里再压一次，
                     * 保证动态壁纸全程静音、不抢导航播报。 */
                    m.setVolume(0f, 0f);
                    if (wantPlay) {
                        try {
                            m.start();
                        } catch (Throwable t) {
                            fail("start: " + t);
                        }
                    }
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                public boolean onError(MediaPlayer m, int what, int extra) {
                    fail("解码错误 " + what + "/" + extra);
                    return true;   // 已处理，别再弹系统对话框
                }
            });
            mp.prepareAsync();
            main.postDelayed(prepareWatchdog, PREPARE_TIMEOUT_MS);
            Log.i(TAG, "prepare " + path);
        } catch (Throwable t) {
            fail("打开失败: " + t);
        }
    }

    private void fail(String why) {
        final String p = path;
        Log.w(TAG, "fail " + p + " : " + why);
        stopAndRelease();
        if (listener != null && p != null) listener.onVideoFailed(p, why);
    }

    /* ---------- TextureView.SurfaceTextureListener ---------- */

    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        prepareIfReady();
    }

    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
        // 尺寸变化由 MediaPlayer 自己按 scaling mode 处理
    }

    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        stopAndRelease();
        return true;
    }

    public void onSurfaceTextureUpdated(SurfaceTexture st) {
    }
}