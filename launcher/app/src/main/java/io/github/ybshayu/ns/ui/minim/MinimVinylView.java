package io.github.ybshayu.ns.ui.minim;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * 极简页·音乐卡的黑胶唱片（用户 2026-12-21：专辑样式照参考图改成黑胶 + 唱臂）。
 *
 * <p>纯 Canvas 绘制，随控件尺寸自适应放大，分四层：
 * <ol>
 *   <li>外圈细亮环（玻璃感）</li>
 *   <li>黑胶盘面：径向渐变 + 5 道同心细纹</li>
 *   <li>中心唱片标：主题强调色实心圆 + 中心轴孔</li>
 *   <li>唱臂：右上支点圆 + 斜杆 + 唱头，压在盘面上</li>
 * </ol>
 */
public class MinimVinylView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 唱片标颜色（默认主题蓝，可由外部换成音源色）。 */
    private int labelColor = 0xFF2F6FED;

    public MinimVinylView(Context c) {
        super(c);
    }

    public void setLabelColor(int color) {
        if (color == labelColor) return;
        labelColor = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float s = Math.min(getWidth(), getHeight());
        if (s <= 0) return;
        float cx = s * 0.44f;
        float cy = s * 0.53f;
        float R = s * 0.41f;

        /* ---- 1. 外圈亮环 ---- */
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.014f);
        p.setColor(0x40FFFFFF);
        cv.drawCircle(cx, cy, R * 1.07f, p);

        /* ---- 2. 黑胶盘面 ---- */
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx - R * 0.25f, cy - R * 0.3f, R * 1.5f,
                new int[]{0xFF33333A, 0xFF1B1B20, 0xFF0A0A0C, 0xFF050506},
                new float[]{0f, 0.45f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, R, p);
        p.setShader(null);

        /* ---- 3. 同心细纹 ---- */
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.005f));
        p.setColor(0x1FFFFFFF);
        for (int i = 0; i < 5; i++) {
            cv.drawCircle(cx, cy, R * (0.52f + 0.10f * i), p);
        }
        /* 左上高光弧，让黑盘有反光感 */
        p.setStrokeWidth(s * 0.02f);
        p.setColor(0x33FFFFFF);
        android.graphics.RectF arc = new android.graphics.RectF(
                cx - R * 0.86f, cy - R * 0.86f, cx + R * 0.86f, cy + R * 0.86f);
        cv.drawArc(arc, 200f, 55f, false, p);

        /* ---- 4. 唱片标 + 轴孔 ---- */
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(cx - R * 0.32f, cy - R * 0.32f, cx + R * 0.32f, cy + R * 0.32f,
                new int[]{lighten(labelColor, 1.55f), labelColor, darken(labelColor, 0.62f)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, R * 0.36f, p);
        p.setShader(null);
        p.setColor(0xFF0B0B0D);
        cv.drawCircle(cx, cy, Math.max(1.5f, R * 0.055f), p);
        /* 标签左下的小高光点（参考图里那点反光） */
        p.setColor(0xCCFFFFFF);
        cv.drawCircle(cx - R * 0.16f, cy + R * 0.20f, Math.max(1.5f, R * 0.035f), p);

        /* ---- 5. 唱臂：支点 + 斜杆 + 唱头 ---- */
        float px = s * 0.735f, py = s * 0.185f;   // 支点
        float tx = s * 0.60f, ty = s * 0.635f;   // 唱头落在盘面上
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(s * 0.026f);
        p.setColor(0xBFF2F4F8);
        cv.drawLine(px, py, tx, ty, p);
        /* 杆上的暗边，避免白杆糊成一片 */
        p.setStrokeWidth(s * 0.008f);
        p.setColor(0x30000000);
        cv.drawLine(px, py - s * 0.02f, tx, ty - s * 0.02f, p);

        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF3C3C44);
        cv.drawCircle(px, py, s * 0.045f, p);
        p.setColor(0xFFE8ECF2);
        cv.drawCircle(px, py, s * 0.022f, p);
        p.setColor(0xFF2B2B31);
        cv.drawCircle(tx, ty, s * 0.038f, p);

        /* ---- 6. 支点旁的小指示灯（参考图里的绿点） ---- */
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.012f);
        p.setColor(0xFF3DDC84);
        cv.drawLine(px + s * 0.03f, py + s * 0.05f, px + s * 0.045f, py + s * 0.115f, p);
    }

    private static int lighten(int c, float f) {
        int r = Math.min(255, (int) (((c >> 16) & 0xFF) * f));
        int g = Math.min(255, (int) (((c >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((c & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int darken(int c, float f) {
        int r = (int) (((c >> 16) & 0xFF) * f);
        int g = (int) (((c >> 8) & 0xFF) * f);
        int b = (int) ((c & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
