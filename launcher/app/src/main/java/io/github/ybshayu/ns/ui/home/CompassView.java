package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

import io.github.ybshayu.ns.ui.Palette;

/**
 * 出行卡行驶方位指南针（自绘表盘）。
 *
 * <p>表盘刻度与方位字随航向旋转（当前朝向始终在正上方），指针固定朝上；
 * 航向数据来自 {@link io.github.ybshayu.ns.data.Heading}，回落高德 CAR_DIRECTION。
 * 没有航向时表盘灰显，不画指针。
 */
public class CompassView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path needle = new Path();

    private float deg = 0f;
    private boolean known = false;

    public CompassView(Context c) {
        super(c);
    }

    /** 航向角（度，正北 0、顺时针）；未知传 -1。 */
    public void setDeg(float bearing) {
        if (bearing < 0f) {
            known = false;
        } else {
            known = true;
            deg = ((bearing % 360f) + 360f) % 360f;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w / 2f;
        float cy = h / 2f;
        float R = Math.min(w, h) / 2f - 3f;

        paint.setShader(null);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);

        /* 外圈 */
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f);
        paint.setColor(Palette.white(known ? 90 : 50));
        canvas.drawCircle(cx, cy, R, paint);

        /* 刻度与方位字（随航向旋转，当前朝向在正上方） */
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(-deg);

        String[] cardinals = {"北", "东", "南", "西"};
        for (int i = 0; i < 12; i++) {
            float a = i * 30f;
            boolean major = i % 3 == 0;
            float r1 = R - 3f;
            float r2 = R - (major ? 12f : 8f);
            paint.setStrokeWidth(major ? 1.4f : 0.8f);
            paint.setColor(Palette.white(known ? 120 : 60));
            canvas.drawLine(
                    (float) Math.sin(Math.toRadians(a)) * r1,
                    -(float) Math.cos(Math.toRadians(a)) * r1,
                    (float) Math.sin(Math.toRadians(a)) * r2,
                    -(float) Math.cos(Math.toRadians(a)) * r2,
                    paint);
        }
        for (int i = 0; i < 4; i++) {
            float a = i * 90f;
            float rr = R * 0.78f;
            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(R * 0.24f);
            paint.setColor(Palette.white(known ? 235 : 110));
            canvas.drawText(cardinals[i],
                    (float) Math.sin(Math.toRadians(a)) * rr,
                    -(float) Math.cos(Math.toRadians(a)) * rr + R * 0.09f,
                    paint);
        }
        canvas.restore();

        /* 指针（固定朝上） */
        if (known) {
            float tipY = cy - R * 0.60f;
            float tailY = cy + R * 0.38f;
            float half = R * 0.17f;
            needle.reset();
            needle.moveTo(cx, tipY);
            needle.lineTo(cx + half, cy);
            needle.lineTo(cx, cy + R * 0.10f);
            needle.lineTo(cx - half, cy);
            needle.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Palette.ACC);
            canvas.drawPath(needle, paint);

            needle.reset();
            needle.moveTo(cx - half * 0.6f, cy + R * 0.10f);
            needle.lineTo(cx, tailY);
            needle.lineTo(cx + half * 0.6f, cy + R * 0.10f);
            needle.close();
            paint.setColor(Palette.white(140));
            canvas.drawPath(needle, paint);

            paint.setColor(Palette.TX);
            canvas.drawCircle(cx, cy, R * 0.07f, paint);
        }
    }
}
