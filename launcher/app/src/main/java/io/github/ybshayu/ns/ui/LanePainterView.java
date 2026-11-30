package io.github.ybshayu.ns.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/**
 * 车道引导箭头视图(LanePainter 的 View 包装)。
 *
 * 与原 ImageView+位图方案布局等价:FIT_CENTER 语义在 painter 内部实现
 * (40x55 设计空间等比缩放居中),颜色走 setColorFilter 相同的传参方式。
 * 三套主页共用,替代 land_N / mm_land_N 两套位图。
 */
public final class LanePainterView extends View {

    private int laneIdx = 0;
    private int color = 0xFFFFFFFF;

    public LanePainterView(Context c) {
        super(c);
    }

    /** 等价于 ImageView.setImageResource + setColorFilter(SRC_IN)。 */
    public void setLane(int backIcon, int tintColor) {
        this.laneIdx = backIcon;
        this.color = tintColor;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() <= 0 || getHeight() <= 0) return;
        LanePainter.draw(canvas, laneIdx, 0f, 0f, getWidth(), getHeight(), color);
    }
}
