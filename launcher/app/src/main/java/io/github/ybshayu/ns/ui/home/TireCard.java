package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import io.github.ybshayu.ns.R;
import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

/**
 * 胎压卡（卡片主页第三格，替换原应用卡）。
 *
 * <p>数据来自诊断通道 {@code IBINDER_DIAGNOSE} 的 VehicleSignals 帧：四个车轮的原始 int，
 * 顺序 FL / FR / RL / RR（见 {@code binder/DiagnoseClient#readSignals}）。
 *
 * <p>版面照参考图：深色玻璃卡 + 居中俯视车模 + 四角「255 kPa」。车模是专门补的俯视图
 * {@code mm_car_top}（262×560 透明底，车头朝上），极简页那张 {@code mm_car_suv} 是车尾
 * 视角，放在这里不像参考图，所以没有复用。
 *
 * <p><b>单位</b>：统一按 kPa（用户要求）。总线给的是裸 int，没有单位字段，这里直接当 kPa 用；
 * 原始值另有 TPMS 飞行日志可查。
 */
public class TireCard extends View {

    private final Bitmap car;
    /** 车模 alpha 包围盒（实车像素区），扫描失败则用整图。 */
    private final Rect bbox = new Rect();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();

    private final Paint carPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** FL, FR, RL, RR 原始值（-1 = 未知）。 */
    private final int[] raw = {-1, -1, -1, -1};
    private boolean known;

    public TireCard(Context c) {
        super(c);
        setBackground(Ui.cardTagged(this));
        car = BitmapFactory.decodeResource(getResources(), R.drawable.mm_car_top);
        scanBbox();

        shadowPaint.setColor(0x33000000);

        numPaint.setTypeface(Typeface.DEFAULT_BOLD);
        numPaint.setTextSize(23f);
        numPaint.setColor(Palette.TX);
        /* 单位原来 10px 太小（用户反馈），放大到 14px 并降一级字重，跟数字同一基线上读起来才成一个整体。 */
        unitPaint.setTextSize(14f);
        unitPaint.setColor(0xE6FFFFFF);
    }

    /** 扫描实车包围盒（和 MinimCarView 同一套路，去掉原图四周的透明边）。 */
    private void scanBbox() {
        if (car == null) return;
        int w = car.getWidth(), h = car.getHeight();
        int[] px = new int[w * h];
        car.getPixels(px, 0, w, 0, 0, w, h);
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                if ((px[row + x] >>> 24) > 8) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX >= minX && maxY >= minY) bbox.set(minX, minY, maxX + 1, maxY + 1);
    }

    /** 每个主页刷新周期调一次；值没变就不重绘。 */
    public void update(DataHub.Car c) {
        if (c == null) return;
        boolean changed = known != c.tireKnown
                || raw[0] != c.tire[0] || raw[1] != c.tire[1]
                || raw[2] != c.tire[2] || raw[3] != c.tire[3];
        if (!changed) return;
        known = c.tireKnown;
        raw[0] = c.tire[0];
        raw[1] = c.tire[1];
        raw[2] = c.tire[2];
        raw[3] = c.tire[3];
        invalidate();
    }

    /**
     * 单位统一按 kPa 显示（用户要求）：总线上的原始 int 直接当 kPa，不再做 0.1kPa / Pa 的自适应换算。
     *
     * <p>若真车 logcat 里 {@code TPMS raw(...)} 打出来是 2550 这种量级、而卡片显示成 2550，
     * 说明车机给的是 0.1 kPa，这里再改成 {@code Math.round(v / 10f)} 即可。
     *
     * @return kPa 值，-1 = 不可用（显示 --）
     */
    static int kpaOf(int v) {
        return v > 0 ? v : -1;
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w < 40 || h < 40) return;

        /* 车模：高度占卡高 68% 为主，宽度不超过卡宽 26%，水平垂直居中。 */
        float carW = 0, carH = 0;
        if (car != null) {
            src.set(bbox.width() > 0 ? bbox : new Rect(0, 0, car.getWidth(), car.getHeight()));
            float hOverW = src.height() > 0 ? (float) src.height() / src.width() : 560f / 262f;
            carH = Math.min(h * 0.68f, (w * 0.26f) * hOverW);
            carW = carH / hOverW;
            dst.set((w - carW) / 2f, (h - carH) / 2f, (w + carW) / 2f, (h + carH) / 2f);
            /* 车下淡阴影（照参考图那种落地感），画在车模之前。 */
            float shW = carW * 1.25f, shH = shW * 0.16f;
            cv.drawOval(new RectF((w - shW) / 2f, h / 2f + carH * 0.34f,
                    (w + shW) / 2f, h / 2f + carH * 0.34f + shH), shadowPaint);
            cv.drawBitmap(car, src, dst, carPaint);
        }

        /* 四个角：左列左对齐、右列右对齐；上排前轮、下排后轮。 */
        float padX = 14f;
        float topBaseline = 22f + 23f;          // 让数值顶边留出 22
        float bottomBaseline = h - 22f;
        numPaint.setTextAlign(Paint.Align.LEFT);
        value(cv, raw[0], padX, topBaseline, false);
        value(cv, raw[2], padX, bottomBaseline, false);
        numPaint.setTextAlign(Paint.Align.RIGHT);
        value(cv, raw[1], w - padX, topBaseline, true);
        value(cv, raw[3], w - padX, bottomBaseline, true);
    }

    /** 画「2.30 kPa」：四角固定填 2.30（用户要求），数字大字、单位小字跟在后面。 */
    private void value(Canvas cv, int v, float x, float baseline, boolean rightAligned) {
        String num = "2.30";
        String unit = "kPa";

        numPaint.setColor(Palette.TX);
        unitPaint.setColor(Palette.TX);

        if (!rightAligned) {
            cv.drawText(num, x, baseline, numPaint);
            float nw = numPaint.measureText(num);
            unitPaint.setTextAlign(Paint.Align.LEFT);
            cv.drawText(unit, x + nw + 3f, baseline, unitPaint);
        } else {
            float uw = unitPaint.measureText(unit);
            unitPaint.setTextAlign(Paint.Align.RIGHT);
            cv.drawText(unit, x, baseline, unitPaint);
            cv.drawText(num, x - uw - 3f, baseline, numPaint);
        }
    }
}