package io.github.ybshayu.ns.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;

/**
 * 矢量图标 -> 位图(供现有 ImageView 槽位零布局改动地替换位图资源)。
 *
 * 24x24 设计空间、1.7 描边(与 IconPaths 规范一致),支持指定色调
 * (null = 极简页由调用方再 setColorFilter)。
 */
public final class Vec {

    private Vec() {
    }

    /** path 渲染为 size x size 位图;strokeW 为 24 空间的线宽;fill=true 时填充。 */
    public static Bitmap bitmap(String d, int size, int color, float strokeW, boolean fill) {
        Path p = PathParser.parse(d);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setColor(color);
        if (fill) {
            pt.setStyle(Paint.Style.FILL);
        } else {
            pt.setStyle(Paint.Style.STROKE);
            pt.setStrokeWidth(strokeW * size / 24f);
            pt.setStrokeCap(Paint.Cap.ROUND);
            pt.setStrokeJoin(Paint.Join.ROUND);
        }
        cv.drawPath(p, pt);
        return bmp;
    }

    /** 描边风格(与 IconPaths 网格一致)。 */
    public static Bitmap stroked(String d, int size, int color) {
        return bitmap(d, size, color, 1.7f, false);
    }

    /**
     * 渲染并按 day/night 语义返回。
     * 极简页昼夜切换由 MinimSkin.night() 决定色调,与位图 pick() 行为对齐。
     */
    public static Bitmap minim(String d, int size, int dayColor, int nightColor) {
        return stroked(d, size, io.github.ybshayu.ns.ui.minim.MinimSkin.night() ? nightColor : dayColor);
    }
}
