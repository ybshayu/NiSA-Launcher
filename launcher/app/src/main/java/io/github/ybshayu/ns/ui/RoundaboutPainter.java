package io.github.ybshayu.ns.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * 环岛出口图标绘制器(三套主页同源)。
 *
 * 结构与原位图一致:三段循环弧(顺时针)+出口号大数字居中;
 * 几何参数 1:1 来自重绘位图的三点定圆拟合,颜色/昼夜由调用方传入。
 */
public final class RoundaboutPainter {

    private RoundaboutPainter() {
    }

    /** 生成 size x size 的环岛出口位图(color 为弧与数字的颜色)。 */
    public static Bitmap bitmap(int num, int size, int color) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(28f * size / 200f);
        p.setStrokeCap(Paint.Cap.ROUND);

        float cx = 100f, cy = 100f, r = 64f;   // 200 设计空间
        float sc = size / 200f;
        cv.scale(sc, sc);
        cv.translate(0, 0);

        android.graphics.Path path = new android.graphics.Path();
        // 三段弧(角度:屏幕系 0=右,顺时针),顺时针方向绘制
        float[][] segs = {{255, 330}, {350, 465}, {480, 600}};   // 350..465 = -10..105, 480..600 = 120..240
        for (float[] seg : segs) {
            android.graphics.Path arc = new android.graphics.Path();
            float a0 = seg[0], a1 = seg[1];
            int n = 30;
            for (int i = 0; i <= n; i++) {
                double a = Math.toRadians(a0 + (a1 - a0) * i / n);
                float x = cx + r * (float) Math.cos(a);
                float y = cy + r * (float) Math.sin(a);
                if (i == 0) arc.moveTo(x, y); else arc.lineTo(x, y);
            }
            cv.drawPath(arc, p);
        }
        // 三个顺时针头(在各段终点 330/105/240)
        float[] tips = {330f, 105f, 240f};
        for (float adeg : tips) {
            double a = Math.toRadians(adeg);
            float bx = cx + r * (float) Math.cos(a);
            float by = cy + r * (float) Math.sin(a);
            float tx = (float) Math.cos(a), ty = (float) Math.sin(a);
            float px = -ty, py = tx;
            android.graphics.Path head = new android.graphics.Path();
            head.moveTo(bx + tx * 26f, by + ty * 26f);
            head.lineTo(bx + px * 18f, by + py * 18f);
            head.lineTo(bx - px * 18f, by - py * 18f);
            head.close();
            p.setStyle(Paint.Style.FILL);
            cv.drawPath(head, p);
            p.setStyle(Paint.Style.STROKE);
        }

        // 数字(粗体,居中偏下)
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(134f);
        p.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = p.getFontMetrics();
        float baseline = 116f - (fm.descent + fm.ascent) / 2f;
        cv.drawText(String.valueOf(num), cx, baseline, p);
        return bmp;
    }
}
