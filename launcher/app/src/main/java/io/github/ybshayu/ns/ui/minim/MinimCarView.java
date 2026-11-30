package io.github.ybshayu.ns.ui.minim;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import io.github.ybshayu.ns.R;

/**
 * 极简导航卡的"车模"（v2.9.0 起路面已按用户要求移除，只留车）。
 *
 * 车模 = 用户提供的香槟色 SUV 俯视图，昼夜双图（mm_car_suv / mm_car_suv_drak，
 * 同一几何：251×284，实车 bbox 144×208，MinimHome.rebuild() 重建时按 MinimSkin 选）。
 *
 * 布局约定（防遮挡的关键）：本视图由 {@link MinimNavCard} 放进竖向布局流的
 * **弹性空档**（weight=1 的 spacer 位）：顶部卡/红绿灯/电子眼/车道行弹出时，
 * 空档自动变矮，结构上车模永远拿不到能盖住其它内容的空间——
 * 空闲时显得大，信息多时自动让位。
 *
 * v2.9.1（用户反馈"太大 + 下方留白"）：
 *  - 车模缩小到 v2.9.0 的 2/3（实车宽约卡宽 41%）；
 *  - 构造期扫描 alpha 求实车像素包围盒，绘制时只画 bbox 区域——原图四周的
 *    透明边不再参与定位，车底正好贴住视图底缘（cj 信息条上方），
 *    下方不再有大片留白。
 */
public class MinimCarView extends View {

    /** 原图带透明边时的兜底比例（实车高/实车宽，144×208 实测）。 */
    private static final float FALLBACK_H_OVER_W = 208f / 144f;

    /** v2.9.1：实车宽目标 = v2.9.0 的 62% × 2/3 ≈ 卡宽 41.3%；高度上限同步 ×2/3。 */
    private static final float CAR_W_FRAC = 0.62f * 2f / 3f;
    private static final float CAR_H_FRAC = 0.92f * 2f / 3f;

    private final Bitmap car;
    /** alpha 包围盒（实车像素区域），构造期扫描一次；空 Rect = 用整图兜底。 */
    private final Rect bbox = new Rect();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final RectF dst = new RectF();

    public MinimCarView(Context c) {
        super(c);
        car = BitmapFactory.decodeResource(getResources(),
                MinimSkin.night() ? R.drawable.mm_car_suv_drak : R.drawable.mm_car_suv);
        scanBbox();
    }

    /** 原图 251×284 带透明边，扫描 alpha>8 的包围盒（实车约 144×208）。 */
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
        if (maxX < minX || maxY < minY) return;   // 全透明兜底：onDraw 用整图
        bbox.set(minX, minY, maxX + 1, maxY + 1);
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w < 10 || h < 10 || car == null) return;

        /* 实车宽 = 卡宽的 41.3%（v2.9.0 的 2/3），实车高不超过空档高度的 61.3%
         *（弹性空档变矮时自动让位）。bbox 裁剪后 carW 就是实车宽，无需还原透明边。 */
        float hOverW = bbox.width() > 0 && bbox.height() > 0
                ? (float) bbox.height() / bbox.width() : FALLBACK_H_OVER_W;
        float carW = Math.min(w * CAR_W_FRAC, (h * CAR_H_FRAC) / hOverW);
        float carH = carW * hOverW;

        if (bbox.width() > 0 && bbox.height() > 0) {
            src.set(bbox);
        } else {
            src.set(0, 0, car.getWidth(), car.getHeight());
        }
        /* 车底贴视图底缘（cj 信息条上方），水平居中。 */
        dst.set((w - carW) / 2f, h - carH, (w + carW) / 2f, h);
        cv.drawBitmap(car, src, dst, paint);
    }
}
