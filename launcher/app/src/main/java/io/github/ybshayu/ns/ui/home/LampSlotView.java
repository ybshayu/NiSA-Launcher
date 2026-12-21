package io.github.ybshayu.ns.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import io.github.ybshayu.ns.ui.Palette;

/**
 * v1.0.5：左侧大卡顶行中间那一格（车速 45 与限速 60 之间）。
 *
 * <p>三种状态自动切换：
 * <ul>
 *   <li>{@link #setLamp} —— 有红绿灯读秒：大数字 + 「红灯 / 绿灯」，颜色随灯色</li>
 *   <li>{@link #setTraffic} —— 没读秒但有路况：畅通 / 缓行 / 拥堵 + 对应颜色</li>
 *   <li>{@link #setIdle} —— 什么都没有：红黄绿三颗灯珠依次呼吸（无限循环，让这一格不空着）</li>
 * </ul>
 * 本 View 自绘、不带玻璃底 —— 底由外层 leftPanel 那张大卡提供。
 */
public class LampSlotView extends View {

    private static final int ST_IDLE = 0, ST_LAMP = 1, ST_TRAFFIC = 2;

    private static final int C_BADGE_WHITE = 0xFFF4F5F7;
    /* 红绿灯胶囊专用色：实心底（上下渐变）+ 底下的亮色标签 */
    private static final int C_RED_TOP = 0xFFF05252;
    private static final int C_RED_BOT = 0xFF9F1239;
    private static final int C_GRN_TOP = 0xFF34D399;
    private static final int C_GRN_BOT = 0xFF0B6B3A;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** v1.0.5：辉光笔 —— 高斯模糊画一圈柔光，替代原来「多层圆角矩形放大」的阶梯做法。 */
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int mode = ST_IDLE;
    private boolean red;
    private int seconds;
    private int level;          // 路况：1 畅通 / 2 缓行 / 3+ 拥堵
    private float breath;       // 呼吸相位 0..1
    /** 胶囊高度占 View 高的比例：信息页 0.44（横向胶囊），卡片页徽章行更矮，用 0.62 才不至于太小。 */
    private float phRatio = 0.54f;
    private ValueAnimator anim;

    public LampSlotView(Context c) {
        super(c);
        /* BlurMaskFilter 只在软件层生效，硬件加速下会被忽略 —— 这一格很小，走软件层代价可以忽略。 */
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        startIdle();
    }

    /** 胶囊高度比例（0..1），供不同宿主按所在行高调整。 */
    public void setPillHeightRatio(float r) {
        phRatio = Math.max(0.20f, Math.min(0.80f, r));
        invalidate();
    }

    /** 有红绿灯读秒。 */
    public void setLamp(boolean redLamp, int secondsLeft) {
        red = redLamp;
        seconds = Math.max(0, secondsLeft);
        mode = ST_LAMP;
        stopIdle();
        invalidate();
    }

    /** 没读秒时的路况（1 畅通 / 2 缓行 / 3 以上拥堵）。 */
    public void setTraffic(int lv) {
        level = lv;
        mode = ST_TRAFFIC;
        stopIdle();
        invalidate();
    }

    /** 什么都没有：三颗灯珠呼吸。 */
    public void setIdle() {
        if (mode == ST_IDLE) return;
        mode = ST_IDLE;
        startIdle();
        invalidate();
    }

    private void startIdle() {
        if (anim != null) {
            if (!anim.isStarted()) anim.start();
            return;
        }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(1600);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                breath = (Float) a.getAnimatedValue();
                if (mode == ST_IDLE) invalidate();
            }
        });
        anim.start();
    }

    private void stopIdle() {
        if (anim != null && anim.isStarted()) anim.cancel();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        paint.setShader(null);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);

        if (mode == ST_IDLE) {
            drawBreathing(canvas, w, h);
            return;
        }
        if (mode == ST_LAMP) {
            drawLampPill(canvas, w, h);
            return;
        }
        /* 路况 */
        String txt = level >= 3 ? "拥堵" : level == 2 ? "缓行" : "畅通";
        int col = level >= 3 ? Palette.RED : level == 2 ? Palette.AMB : Palette.GRN2;
        paint.setColor(col);
        paint.setTextSize(w * 0.24f);
        canvas.drawText(txt, w / 2f, h * 0.54f, paint);
        paint.setTextSize(w * 0.15f);
        paint.setColor(Palette.TX2);
        canvas.drawText("路况", w / 2f, h * 0.78f, paint);
    }

    /** 读秒态：独立一套样式 —— 灯色实心胶囊（横向 pill）+ 左侧白色灯点 + 白色大数字，
     *  刻意不用「白底圆 + 彩色环」，免得和左右两张白底圆牌（时速 45 / 限速 60）撞脸。 */
    private void drawLampPill(Canvas canvas, float w, float h) {
        int top = red ? C_RED_TOP : C_GRN_TOP;
        int bot = red ? C_RED_BOT : C_GRN_BOT;
        int glow = red ? Palette.RED : Palette.GRN2;

        /* v1.0.5：参照两侧 88 的圆牌放大 —— 胶囊 94% 宽、高 0.69h（≈88），整格内垂直居中；
         * 下方「红灯 / 绿灯」小字按用户要求删掉，所以纵向只剩一个胶囊，位置整体居中。 */
        float pw = w * 0.94f;
        float ph = h * phRatio;
        float cx = w / 2f;
        float cy = h * 0.50f;
        RectF box = new RectF(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f);
        float radius = ph / 2f;

        /* 外发光：高斯模糊一圈，半径压在左右余量之内，四周均匀渐隐。 */
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(null);
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setColor(glow);
        glowPaint.setAlpha(170);
        glowPaint.setMaskFilter(new BlurMaskFilter(Math.max(3f, ph * 0.07f),
                BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(box, radius, radius, glowPaint);
        glowPaint.setMaskFilter(null);

        /* 胶囊主体：竖向渐变（红 / 绿各一套） */
        paint.setShader(new LinearGradient(0, box.top, 0, box.bottom, top, bot,
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(box, radius, radius, paint);
        paint.setShader(null);

        /* 左侧灯点：白色灯芯，一眼能看出是"灯" */
        float dotR = ph * 0.12f;
        float dotX = box.left + ph * 0.22f;
        paint.setColor(0xE6FFFFFF);
        canvas.drawCircle(dotX, cy, dotR, paint);

        /* 白色数字，落在灯点右侧；中心往灯点方向偏（原来在灯点到右缘中点，偏右）。 */
        String num = seconds > 0 ? String.valueOf(seconds) : "--";
        paint.setColor(0xFFFFFFFF);
        float size = ph * 0.60f;
        paint.setTextSize(size);
        float startX = dotX + dotR * 1.7f;
        float avail = box.right - startX - w * 0.04f;
        float nw = paint.measureText(num);
        if (nw > avail) {                       // 三位数缩排，不顶胶囊边
            size *= avail / nw;
            paint.setTextSize(size);
        }
        float numCenter = startX + avail * 0.38f;
        float numBaseline = cy + size * 0.35f;
        /* 黑色描边：先描一圈黑边，再填白字，保证红/绿底上数字看得清。 */
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, size * 0.09f));
        paint.setColor(0xFF1A1A1A);
        canvas.drawText(num, numCenter, numBaseline, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        canvas.drawText(num, numCenter, numBaseline, paint);

        /* v1.0.5：按用户要求删掉胶囊下方的「红灯 / 绿灯」小字，只留胶囊本身。
         * 灯色靠胶囊的红 / 绿渐变区分，不再有文字标签。 */
    }

    /** 待机：红黄绿三颗灯珠按相位依次亮起再暗下，循环不停。 */
    private void drawBreathing(Canvas canvas, float w, float h) {
        int[] cols = {Palette.RED, Palette.AMB, Palette.GRN2};
        float r = Math.min(w, h) * 0.072f;
        float gap = r * 3.2f;
        float cy = h * 0.44f;
        for (int i = 0; i < 3; i++) {
            float phase = (breath + i / 3f) % 1f;
            float a = (float) Math.sin(Math.PI * phase);
            paint.setColor(cols[i]);
            paint.setAlpha((int) (255 * (0.16f + 0.84f * a)));
            canvas.drawCircle(w / 2f + (i - 1) * gap, cy, r, paint);
        }
        paint.setAlpha(255);
        paint.setTextSize(w * 0.15f);
        paint.setColor(Palette.TX2);
        canvas.drawText("待灯", w / 2f, h * 0.78f, paint);
    }
}