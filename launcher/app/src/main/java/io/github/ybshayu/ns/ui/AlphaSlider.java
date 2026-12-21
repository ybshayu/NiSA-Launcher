package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * v1.0.5：设置页「导航卡不透明度」滑块。
 *
 * <p>项目里所有界面都是代码布局、没有 XML drawable，系统 SeekBar 在这台车机（240dpi）
 * 上轨道极粗、thumb 超出卡片被裁 —— 实测 2026-12-17。所以自绘一条：
 * 细轨道 + 蓝色已选段 + 白底蓝心圆点，样式和 Palette.ACC 一致。
 *
 * <p>取值 10..100（%），100 = 设计原样。尺寸由外部 LayoutParams 给（设计空间像素）。
 */
public class AlphaSlider extends View {

    public interface OnChange {
        /** 拖动中每次值变化（用于实时预览，不要在这里做磁盘 IO）。 */
        void onChanged(int pct, boolean fromUser);

        /** 手指离开（这里再落盘，拖动过程不写文件）。 */
        void onReleased(int pct);
    }

    public static final int MIN = 10;
    public static final int MAX = 100;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private int pct = MAX;
    private OnChange cb;

    public AlphaSlider(Context c) {
        super(c);
        setClickable(true);
    }

    public void setOnChange(OnChange l) {
        cb = l;
    }

    public int getPct() {
        return pct;
    }

    public void setPct(int p) {
        pct = p < MIN ? MIN : (p > MAX ? MAX : p);
        invalidate();
    }

    private float pad() {
        return 15f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cy = getHeight() / 2f;
        float x0 = pad(), x1 = getWidth() - pad();
        float t = (pct - MIN) / (float) (MAX - MIN);
        float x = x0 + (x1 - x0) * t;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33FFFFFF);
        bar.set(x0, cy - 4f, x1, cy + 4f);
        canvas.drawRoundRect(bar, 4f, 4f, paint);
        if (x > x0) {
            paint.setColor(Palette.ACC);
            bar.set(x0, cy - 4f, x, cy + 4f);
            canvas.drawRoundRect(bar, 4f, 4f, paint);
        }
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, cy, 13f, paint);
        paint.setColor(Palette.ACC);
        canvas.drawCircle(x, cy, 8f, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                /* 点在轨道上直接跳过去，再跟着手指走 */
                getParent().requestDisallowInterceptTouchEvent(true);
                handle(e.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                handle(e.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                handle(e.getX());
                getParent().requestDisallowInterceptTouchEvent(false);
                if (cb != null) cb.onReleased(pct);
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private void handle(float px) {
        float x0 = pad(), x1 = getWidth() - pad();
        if (x1 <= x0) return;
        float t = (px - x0) / (x1 - x0);
        if (t < 0f) t = 0f;
        if (t > 1f) t = 1f;
        int p = Math.round(MIN + t * (MAX - MIN));
        if (p == pct) return;
        pct = p;
        invalidate();
        if (cb != null) cb.onChanged(pct, true);
    }
}