package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

/**
 * 超速提醒：桌面四边红色光带闪烁（v2.1.1，替代原来的文字 toast）。
 *
 * <p>用户要求和高德一样"整个桌面边缘红色闪烁"，不再弹看不清的小字。
 * 纯显示层：不 clickable、{@link #onTouchEvent} 恒 false，挂在 stage 上
 * 盖在三套主页和 Dock 之上、toast 之下，**不拦截任何触摸**。
 *
 * <p>{@link #flash()} 亮 300ms / 灭 300ms，共 5 个亮相（约 3 秒）后淡出并隐藏。
 * 昼夜同用红色；只有亮/灭切换那一帧重绘（每秒 2~3 次），性能开销可忽略。
 * 触发限流（60 秒一次）在 ScenarioEngine，本类只负责画。
 */
public class EdgeFlashView extends View {

    private static final long PHASE_MS = 300;
    private static final int CYCLES = 5;
    private static final int RED = 0xFFFF3B30;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Paint p = new Paint();

    private Shader top, bottom, left, right;
    private int w, h;

    private boolean flashing;
    private boolean bright = true;
    private int brightCount;

    public EdgeFlashView(Context c) {
        super(c);
        setVisibility(GONE);
    }

    /** 触发一次闪烁；正在闪时忽略。 */
    public void flash() {
        if (flashing) return;
        flashing = true;
        bright = true;
        brightCount = 1;
        setVisibility(VISIBLE);
        setAlpha(1f);
        invalidate();
        main.postDelayed(step, PHASE_MS);
    }

    private final Runnable step = new Runnable() {
        public void run() {
            if (!flashing) return;
            bright = !bright;
            if (bright) brightCount++;
            setAlpha(bright ? 1f : 0.25f);
            invalidate();
            if (brightCount >= CYCLES && bright) {
                flashing = false;
                animate().alpha(0f).setDuration(250).withEndAction(new Runnable() {
                    public void run() {
                        setVisibility(GONE);
                    }
                }).start();
                return;
            }
            main.postDelayed(step, PHASE_MS);
        }
    };

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        this.w = w;
        this.h = h;
        int d = edgeDepth();
        top = new LinearGradient(0, 0, 0, d, RED, Color.TRANSPARENT, Shader.TileMode.CLAMP);
        bottom = new LinearGradient(0, h, 0, h - d, RED, Color.TRANSPARENT, Shader.TileMode.CLAMP);
        left = new LinearGradient(0, 0, d, 0, RED, Color.TRANSPARENT, Shader.TileMode.CLAMP);
        right = new LinearGradient(w, 0, w - d, 0, RED, Color.TRANSPARENT, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (w <= 0 || h <= 0) return;
        int d = edgeDepth();
        p.setShader(top);
        canvas.drawRect(0, 0, w, d, p);
        p.setShader(bottom);
        canvas.drawRect(0, h - d, w, h, p);
        p.setShader(left);
        canvas.drawRect(0, 0, d, h, p);
        p.setShader(right);
        canvas.drawRect(w - d, 0, w, h, p);
        p.setShader(null);
    }

    /** 光带厚度：短边的 9%（720 设计空间里约 65px）。 */
    private int edgeDepth() {
        return Math.max(24, (int) (Math.min(w, h) * 0.09f));
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        return false;   // 纯显示，绝不拦截触摸
    }

    @Override
    protected void onDetachedFromWindow() {
        main.removeCallbacks(step);
        super.onDetachedFromWindow();
    }
}
