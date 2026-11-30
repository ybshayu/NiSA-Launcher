package io.github.ybshayu.ns.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathEffect;
import android.graphics.Typeface;

/**
 * 车道引导箭头绘制器(三套主页同源)。
 *
 * 84 种车道状态 = 参数化组件拼装(直头杆/左右横头/左右下钩/T横杆/邻道杆/U掉头/公交/可变),
 * 设计空间 40x55,与原位图几何 1:1;笔画粗细、颜色、昼夜由调用方传入。
 * 由 tools/gen_lanes2.py 的布局表自动转译生成,勿手改 case 内容。
 */
public final class LanePainter {

    private LanePainter() {
    }

    /** 画第 idx 号车道(0..83)到 canvas,绘制区域为 (0,0,w,h),颜色 color。 */
    public static void draw(Canvas canvas, int idx, float left, float top, float w, float h, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        G g = new G(canvas, p, left, top, w, h);
        switch (idx < 0 || idx > 83 ? 0 : idx) {
            case 0:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
            break;
            case 1:
        g.strokePoly(new float[]{20f,49f,20f,27f,11f,27f}, 6.2f, 5.5f);
        g.fillPoly(new float[]{4f,27f,12.5f,20.4f,12.5f,33.6f});
            break;
            case 2:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,28f,12f,28f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,28f,13.5f,21.4f,13.5f,34.6f});
            break;
            case 3:
        g.strokePoly(new float[]{20f,49f,20f,27f,29f,27f}, 6.2f, 5.5f);
        g.fillPoly(new float[]{36f,27f,27.5f,20.4f,27.5f,33.6f});
            break;
            case 4:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,28f,28f,28f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,28f,26.5f,21.4f,26.5f,34.6f});
            break;
            case 5:
        g.strokePoly(new float[]{12f,49f,12f,22f,20f,11f,28f,22f,28f,44f}, 6.2f, 6f);
        g.fillPoly(new float[]{28f,51f,21.4f,42.5f,34.6f,42.5f});
            break;
            case 6:
        g.strokePoly(new float[]{20f,52f,20f,18f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,18f,29f,18f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,18f,12.5f,11.4f,12.5f,24.6f});
        g.fillPoly(new float[]{36f,18f,27.5f,11.4f,27.5f,24.6f});
            break;
            case 7:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,12f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,26f,13.5f,19.4f,13.5f,32.6f});
        g.strokePoly(new float[]{20f,26f,28f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,26f,26.5f,19.4f,26.5f,32.6f});
            break;
            case 8:
        g.strokePoly(new float[]{13f,49f,13f,18f,20f,9f,27f,18f,27f,42f}, 6.2f, 6.5f);
        g.fillPoly(new float[]{27f,49f,20.4f,40.5f,33.6f,40.5f});
            break;
            case 9:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,36f,28f,36f,28f,44f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,50f,23f,44f,33f,44f});
            break;
            case 10:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,30f,26f,30f,38f}, 6.2f, 3f);
        g.fillPoly(new float[]{30f,44f,25f,37.5f,35f,37.5f});
            break;
            case 11:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,10f,26f,10f,38f}, 6.2f, 3f);
        g.fillPoly(new float[]{10f,44f,5f,37.5f,15f,37.5f});
            break;
            case 12:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,32f,12f,32f,12f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,46f,7f,40f,17f,40f});
        g.strokePoly(new float[]{20f,24f,30f,24f,30f,36f}, 6.2f, 3f);
        g.fillPoly(new float[]{30f,42f,25f,35.5f,35f,35.5f});
            break;
            case 13:
        g.strokePoly(new float[]{13f,50f,13f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{13f,7f,6.4f,15.5f,19.6f,15.5f});
        g.strokePoly(new float[]{27f,50f,27f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{27f,7f,20.4f,15.5f,33.6f,15.5f});
            break;
            case 14:
        g.strokePoly(new float[]{8f,25f,8f,52f}, 6.2f, 0f);
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,12f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,30f,13.5f,23.4f,13.5f,36.6f});
        g.strokePoly(new float[]{20f,40f,12f,40f,12f,48f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,54f,7f,48f,17f,48f});
            break;
            case 15:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
            break;
            case 16:
        g.strokePoly(new float[]{20f,49f,20f,27f,11f,27f}, 6.2f, 5.5f);
        g.fillPoly(new float[]{4f,27f,12.5f,20.4f,12.5f,33.6f});
            break;
            case 17:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,12f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,26f,13.5f,19.4f,13.5f,32.6f});
            break;
            case 18:
        g.strokePoly(new float[]{20f,49f,20f,27f,29f,27f}, 6.2f, 5.5f);
        g.fillPoly(new float[]{36f,27f,27.5f,20.4f,27.5f,33.6f});
            break;
            case 19:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,28f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,26f,26.5f,19.4f,26.5f,32.6f});
            break;
            case 20:
        g.strokePoly(new float[]{12f,49f,12f,22f,20f,11f,28f,22f,28f,44f}, 6.2f, 6f);
        g.fillPoly(new float[]{28f,51f,21.4f,42.5f,34.6f,42.5f});
            break;
            case 21:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,12f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,30f,13.5f,23.4f,13.5f,36.6f});
        g.strokePoly(new float[]{20f,30f,28f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,30f,26.5f,23.4f,26.5f,36.6f});
            break;
            case 22:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,10f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{3f,30f,11.5f,23.4f,11.5f,36.6f});
        g.strokePoly(new float[]{20f,30f,30f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{37f,30f,28.5f,23.4f,28.5f,36.6f});
            break;
            case 23:
        g.strokePoly(new float[]{13f,49f,13f,18f,20f,9f,27f,18f,27f,42f}, 6.2f, 6.5f);
        g.fillPoly(new float[]{27f,49f,20.4f,40.5f,33.6f,40.5f});
            break;
            case 24:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,36f,12f,36f,12f,44f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,50f,7f,44f,17f,44f});
            break;
            case 25:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,12f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,30f,13.5f,23.4f,13.5f,36.6f});
        g.strokePoly(new float[]{20f,40f,28f,40f,28f,48f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,54f,23f,48f,33f,48f});
            break;
            case 26:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,28f,28f,28f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,28f,26.5f,21.4f,26.5f,34.6f});
        g.strokePoly(new float[]{20f,32f,12f,32f,12f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,46f,7f,40f,17f,40f});
            break;
            case 27:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,28f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,26f,26.5f,19.4f,26.5f,32.6f});
        g.strokePoly(new float[]{20f,34f,12f,34f,12f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,48f,7f,42f,17f,42f});
            break;
            case 28:
        g.strokePoly(new float[]{13f,50f,13f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{13f,7f,6.4f,15.5f,19.6f,15.5f});
        g.strokePoly(new float[]{27f,50f,27f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{27f,7f,20.4f,15.5f,33.6f,15.5f});
            break;
            case 29:
        g.strokePoly(new float[]{7f,15f,7f,52f}, 6.2f, 0f);
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,12f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,30f,13.5f,23.4f,13.5f,36.6f});
        g.strokePoly(new float[]{20f,30f,28f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,30f,26.5f,23.4f,26.5f,36.6f});
        g.strokePoly(new float[]{20f,40f,12f,40f,12f,48f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,54f,7f,48f,17f,48f});
            break;
            case 30:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,32f,10f,32f}, 6.2f, 3f);
        g.fillPoly(new float[]{3f,32f,11.5f,25.4f,11.5f,38.6f});
            break;
            case 31:
        g.strokePoly(new float[]{20f,49f,20f,32f,11f,32f}, 6.2f, 5.5f);
        g.fillPoly(new float[]{4f,32f,12.5f,25.4f,12.5f,38.6f});
            break;
            case 32:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,32f,30f,32f}, 6.2f, 3f);
        g.fillPoly(new float[]{37f,32f,28.5f,25.4f,28.5f,38.6f});
            break;
            case 33:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,28f,10f,28f}, 6.2f, 3f);
        g.fillPoly(new float[]{3f,28f,11.5f,21.4f,11.5f,34.6f});
        g.strokePoly(new float[]{20f,28f,30f,28f}, 6.2f, 3f);
        g.fillPoly(new float[]{37f,28f,28.5f,21.4f,28.5f,34.6f});
            break;
            case 34:
        g.strokePoly(new float[]{20f,52f,20f,20f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,20f,29f,20f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,20f,12.5f,13.4f,12.5f,26.6f});
        g.fillPoly(new float[]{36f,20f,27.5f,13.4f,27.5f,26.6f});
            break;
            case 35:
        g.strokePoly(new float[]{20f,52f,20f,26f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,26f,29f,26f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,26f,12.5f,19.4f,12.5f,32.6f});
        g.fillPoly(new float[]{36f,26f,27.5f,19.4f,27.5f,32.6f});
            break;
            case 36:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,32f,12f,32f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,32f,13.5f,25.4f,13.5f,38.6f});
        g.strokePoly(new float[]{20f,32f,28f,32f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,32f,26.5f,25.4f,26.5f,38.6f});
            break;
            case 37:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,12f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,30f,13.5f,23.4f,13.5f,36.6f});
        g.strokePoly(new float[]{20f,20f,28f,20f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,20f,26.5f,13.4f,26.5f,26.6f});
        g.strokePoly(new float[]{20f,38f,12f,38f,12f,46f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,52f,7f,46f,17f,46f});
            break;
            case 38:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,28f,30f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,30f,26.5f,23.4f,26.5f,36.6f});
        g.strokePoly(new float[]{20f,20f,12f,20f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,20f,13.5f,13.4f,13.5f,26.6f});
        g.strokePoly(new float[]{20f,38f,28f,38f,28f,46f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,52f,23f,46f,33f,46f});
            break;
            case 39:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,36f,12f,36f,12f,44f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,50f,7f,44f,17f,44f});
            break;
            case 40:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,30f,10f,30f,10f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{10f,48f,5f,41.5f,15f,41.5f});
            break;
            case 41:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,28f,30f,28f,30f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{30f,46f,25f,39.5f,35f,39.5f});
            break;
            case 42:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,34f,12f,34f,12f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,48f,7f,42f,17f,42f});
        g.strokePoly(new float[]{20f,28f,30f,28f,30f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{30f,46f,25f,39.5f,35f,39.5f});
            break;
            case 43:
        g.strokePoly(new float[]{26f,50f,26f,16f,12f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,16f,13.5f,9.4f,13.5f,22.6f});
        g.strokePoly(new float[]{26f,28f,16f,28f,16f,36f}, 6.2f, 3f);
        g.fillPoly(new float[]{16f,42f,11f,36f,21f,36f});
        g.strokePoly(new float[]{34f,18f,34f,50f}, 6.2f, 0f);
            break;
            case 44:
        g.strokePoly(new float[]{14f,50f,14f,16f,28f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{35f,16f,26.5f,9.4f,26.5f,22.6f});
        g.strokePoly(new float[]{14f,28f,24f,28f,24f,36f}, 6.2f, 3f);
        g.fillPoly(new float[]{24f,42f,19f,36f,29f,36f});
        g.strokePoly(new float[]{6f,18f,6f,50f}, 6.2f, 0f);
            break;
            case 45:
        g.strokePoly(new float[]{20f,50f,20f,16f,28f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{35f,16f,26.5f,9.4f,26.5f,22.6f});
        g.strokePoly(new float[]{20f,28f,12f,28f,12f,36f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,42f,7f,36f,17f,36f});
            break;
            case 46:
        g.strokePoly(new float[]{20f,50f,20f,16f,12f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,16f,13.5f,9.4f,13.5f,22.6f});
        g.strokePoly(new float[]{20f,28f,28f,28f,28f,36f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,42f,23f,36f,33f,36f});
            break;
            case 47:
        g.strokePoly(new float[]{8f,15f,8f,44f,13f,49f}, 6.2f, 4f);
        g.strokePoly(new float[]{22f,50f,22f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{22f,7f,15.4f,15.5f,28.6f,15.5f});
        g.strokePoly(new float[]{22f,22f,12f,22f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,22f,13.5f,15.4f,13.5f,28.6f});
        g.strokePoly(new float[]{22f,34f,30f,34f,30f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{30f,48f,25f,42f,35f,42f});
            break;
            case 48:
        g.strokePoly(new float[]{26f,50f,26f,16f,12f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,16f,13.5f,9.4f,13.5f,22.6f});
        g.strokePoly(new float[]{26f,30f,16f,30f,16f,38f}, 6.2f, 3f);
        g.fillPoly(new float[]{16f,44f,11f,38f,21f,38f});
        g.strokePoly(new float[]{34f,20f,34f,50f}, 6.2f, 0f);
            break;
            case 49:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,22f,12f,22f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,22f,13.5f,15.4f,13.5f,28.6f});
        g.strokePoly(new float[]{20f,34f,12f,34f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,34f,13.5f,27.4f,13.5f,40.6f});
            break;
            case 50:
        g.strokePoly(new float[]{20f,50f,20f,14f,28f,14f}, 6.2f, 5f);
        g.fillPoly(new float[]{35f,14f,26.5f,7.4f,26.5f,20.6f});
        g.strokePoly(new float[]{20f,34f,12f,34f,12f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,48f,7f,42f,17f,42f});
            break;
            case 51:
        g.strokePoly(new float[]{20f,52f,20f,18f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,18f,29f,18f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,18f,12.5f,11.4f,12.5f,24.6f});
        g.fillPoly(new float[]{36f,18f,27.5f,11.4f,27.5f,24.6f});
        g.strokePoly(new float[]{20f,34f,12f,34f,12f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,48f,7f,42f,17f,42f});
            break;
            case 52:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,24f,28f,24f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,24f,26.5f,17.4f,26.5f,30.6f});
        g.strokePoly(new float[]{20f,36f,12f,36f,12f,44f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,50f,7f,44f,17f,44f});
            break;
            case 53:
        g.strokePoly(new float[]{20f,50f,20f,18f,12f,18f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,18f,13.5f,11.4f,13.5f,24.6f});
        g.strokePoly(new float[]{20f,34f,28f,34f,28f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,48f,23f,42f,33f,42f});
            break;
            case 54:
        g.text("公交", 14f, 10f, 11f);
        g.fillRoundRect(4f,22f,24f,34f,3.5f);
        g.fillRoundRect(6.5f,24.5f,13f,29f,1.5f);
        g.fillRoundRect(15f,24.5f,21.5f,29f,1.5f);
        g.fillOval(5.5f,29.5f,14.5f,38.5f);
        g.fillOval(13.5f,29.5f,22.5f,38.5f);
        g.strokePoly(new float[]{30f,40f,30f,18f}, 5.58f, 0f);
        g.fillPoly(new float[]{30f,11f,24.5f,18f,35.5f,18f});
            break;
            case 55:
        g.strokePoly(new float[]{8f,10.0f,8f,14.2f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,18.4f,8f,22.6f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,26.8f,8f,31.0f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,35.2f,8f,39.4f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,43.6f,8f,47.8f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,10.0f,32f,14.2f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,18.4f,32f,22.6f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,26.8f,32f,31.0f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,35.2f,32f,39.4f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,43.6f,32f,47.8f}, 4.96f, 0f);
        g.text("可", 20f, 18f, 10.5f);
        g.text("变", 20f, 30f, 10.5f);
            break;
            case 56:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,12f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,26f,13.5f,19.4f,13.5f,32.6f});
        g.strokePoly(new float[]{20f,40f,12f,40f,12f,48f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,54f,7f,48f,17f,48f});
            break;
            case 57:
        g.strokePoly(new float[]{20f,50f,20f,16f,28f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{35f,16f,26.5f,9.4f,26.5f,22.6f});
        g.strokePoly(new float[]{20f,32f,12f,32f,12f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,46f,7f,40f,17f,40f});
            break;
            case 58:
        g.strokePoly(new float[]{20f,52f,20f,20f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,20f,29f,20f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,20f,12.5f,13.4f,12.5f,26.6f});
        g.fillPoly(new float[]{36f,20f,27.5f,13.4f,27.5f,26.6f});
        g.strokePoly(new float[]{20f,36f,12f,36f,12f,44f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,50f,7f,44f,17f,44f});
            break;
            case 59:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,28f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,26f,26.5f,19.4f,26.5f,32.6f});
        g.strokePoly(new float[]{20f,40f,12f,40f,12f,48f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,54f,7f,48f,17f,48f});
            break;
            case 60:
        g.strokePoly(new float[]{20f,50f,20f,20f,12f,20f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,20f,13.5f,13.4f,13.5f,26.6f});
        g.strokePoly(new float[]{20f,32f,28f,32f,28f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,46f,23f,40f,33f,40f});
            break;
            case 61:
        g.text("公交", 14f, 10f, 11f);
        g.fillRoundRect(4f,22f,24f,34f,3.5f);
        g.fillRoundRect(6.5f,24.5f,13f,29f,1.5f);
        g.fillRoundRect(15f,24.5f,21.5f,29f,1.5f);
        g.fillOval(5.5f,29.5f,14.5f,38.5f);
        g.fillOval(13.5f,29.5f,22.5f,38.5f);
        g.strokePoly(new float[]{30f,40f,30f,18f}, 5.58f, 0f);
        g.fillPoly(new float[]{30f,11f,24.5f,18f,35.5f,18f});
            break;
            case 62:
        g.strokePoly(new float[]{8f,10.0f,8f,14.2f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,18.4f,8f,22.6f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,26.8f,8f,31.0f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,35.2f,8f,39.4f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,43.6f,8f,47.8f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,10.0f,32f,14.2f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,18.4f,32f,22.6f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,26.8f,32f,31.0f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,35.2f,32f,39.4f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,43.6f,32f,47.8f}, 4.96f, 0f);
        g.text("可", 20f, 18f, 10.5f);
        g.text("变", 20f, 30f, 10.5f);
            break;
            case 63:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
            break;
            case 64:
        g.strokePoly(new float[]{20f,49f,20f,27f,11f,27f}, 6.2f, 5.5f);
        g.fillPoly(new float[]{4f,27f,12.5f,20.4f,12.5f,33.6f});
            break;
            case 65:
        g.strokePoly(new float[]{20f,49f,20f,27f,29f,27f}, 6.2f, 5.5f);
        g.fillPoly(new float[]{36f,27f,27.5f,20.4f,27.5f,33.6f});
            break;
            case 66:
        g.strokePoly(new float[]{12f,49f,12f,22f,20f,11f,28f,22f,28f,44f}, 6.2f, 6f);
        g.fillPoly(new float[]{28f,51f,21.4f,42.5f,34.6f,42.5f});
            break;
            case 67:
        g.strokePoly(new float[]{28f,49f,28f,22f,20f,11f,12f,22f,12f,44f}, 6.2f, 6f);
        g.fillPoly(new float[]{12f,51f,5.4f,42.5f,18.6f,42.5f});
            break;
            case 68:
        g.strokePoly(new float[]{13f,50f,13f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{13f,7f,6.4f,15.5f,19.6f,15.5f});
        g.strokePoly(new float[]{27f,50f,27f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{27f,7f,20.4f,15.5f,33.6f,15.5f});
            break;
            case 69:
        g.text("公交", 14f, 10f, 11f);
        g.fillRoundRect(4f,22f,24f,34f,3.5f);
        g.fillRoundRect(6.5f,24.5f,13f,29f,1.5f);
        g.fillRoundRect(15f,24.5f,21.5f,29f,1.5f);
        g.fillOval(5.5f,29.5f,14.5f,38.5f);
        g.fillOval(13.5f,29.5f,22.5f,38.5f);
        g.strokePoly(new float[]{30f,40f,30f,18f}, 5.58f, 0f);
        g.fillPoly(new float[]{30f,11f,24.5f,18f,35.5f,18f});
            break;
            case 70:
        g.strokePoly(new float[]{8f,10.0f,8f,14.2f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,18.4f,8f,22.6f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,26.8f,8f,31.0f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,35.2f,8f,39.4f}, 4.96f, 0f);
        g.strokePoly(new float[]{8f,43.6f,8f,47.8f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,10.0f,32f,14.2f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,18.4f,32f,22.6f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,26.8f,32f,31.0f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,35.2f,32f,39.4f}, 4.96f, 0f);
        g.strokePoly(new float[]{32f,43.6f,32f,47.8f}, 4.96f, 0f);
        g.text("可", 20f, 18f, 10.5f);
        g.text("变", 20f, 30f, 10.5f);
            break;
            case 71:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,22f,12f,22f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,22f,13.5f,15.4f,13.5f,28.6f});
        g.strokePoly(new float[]{20f,34f,28f,34f,28f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,48f,23f,42f,33f,42f});
            break;
            case 72:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,18f,12f,18f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,18f,13.5f,11.4f,13.5f,24.6f});
        g.strokePoly(new float[]{20f,26f,28f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,26f,26.5f,19.4f,26.5f,32.6f});
        g.strokePoly(new float[]{20f,38f,28f,38f,28f,46f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,52f,23f,46f,33f,46f});
            break;
            case 73:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,26f,12f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{5f,26f,13.5f,19.4f,13.5f,32.6f});
        g.strokePoly(new float[]{20f,40f,12f,40f,12f,48f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,54f,7f,48f,17f,48f});
            break;
            case 74:
        g.strokePoly(new float[]{20f,50f,20f,18f,12f,18f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,18f,13.5f,11.4f,13.5f,24.6f});
        g.strokePoly(new float[]{20f,30f,12f,30f,12f,38f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,44f,7f,38f,17f,38f});
            break;
            case 75:
        g.strokePoly(new float[]{20f,50f,20f,16f,28f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{35f,16f,26.5f,9.4f,26.5f,22.6f});
        g.strokePoly(new float[]{20f,28f,12f,28f,12f,36f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,42f,7f,36f,17f,36f});
            break;
            case 76:
        g.strokePoly(new float[]{20f,52f,20f,18f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,18f,29f,18f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,18f,12.5f,11.4f,12.5f,24.6f});
        g.fillPoly(new float[]{36f,18f,27.5f,11.4f,27.5f,24.6f});
        g.strokePoly(new float[]{20f,32f,12f,32f,12f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,46f,7f,40f,17f,40f});
            break;
            case 77:
        g.strokePoly(new float[]{20f,52f,20f,20f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,20f,29f,20f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,20f,12.5f,13.4f,12.5f,26.6f});
        g.fillPoly(new float[]{36f,20f,27.5f,13.4f,27.5f,26.6f});
        g.strokePoly(new float[]{20f,34f,12f,34f,12f,42f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,48f,7f,42f,17f,42f});
            break;
            case 78:
        g.strokePoly(new float[]{20f,52f,20f,16f}, 6.2f, 0f);
        g.strokePoly(new float[]{11f,16f,29f,16f}, 6.2f, 0f);
        g.fillPoly(new float[]{4f,16f,12.5f,9.4f,12.5f,22.6f});
        g.fillPoly(new float[]{36f,16f,27.5f,9.4f,27.5f,22.6f});
        g.strokePoly(new float[]{20f,30f,12f,30f,12f,38f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,44f,7f,38f,17f,38f});
            break;
            case 79:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,36f,12f,36f,12f,44f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,50f,7f,44f,17f,44f});
        g.strokePoly(new float[]{20f,26f,28f,26f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,26f,26.5f,19.4f,26.5f,32.6f});
            break;
            case 80:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,32f,12f,32f,12f,40f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,46f,7f,40f,17f,40f});
        g.strokePoly(new float[]{20f,22f,28f,22f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,22f,26.5f,15.4f,26.5f,28.6f});
            break;
            case 81:
        g.strokePoly(new float[]{20f,50f,20f,15f}, 6.2f, 0f);
        g.fillPoly(new float[]{20f,7f,13.4f,15.5f,26.6f,15.5f});
        g.strokePoly(new float[]{20f,38f,12f,38f,12f,46f}, 6.2f, 3f);
        g.fillPoly(new float[]{12f,52f,7f,46f,17f,46f});
        g.strokePoly(new float[]{20f,28f,28f,28f}, 6.2f, 3f);
        g.fillPoly(new float[]{35f,28f,26.5f,21.4f,26.5f,34.6f});
            break;
            case 82:
        g.strokePoly(new float[]{20f,50f,20f,16f,12f,16f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,16f,13.5f,9.4f,13.5f,22.6f});
        g.strokePoly(new float[]{20f,30f,28f,30f,28f,38f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,44f,23f,38f,33f,38f});
            break;
            case 83:
        g.strokePoly(new float[]{20f,50f,20f,14f,12f,14f}, 6.2f, 5f);
        g.fillPoly(new float[]{5f,14f,13.5f,7.4f,13.5f,20.6f});
        g.strokePoly(new float[]{20f,26f,28f,26f,28f,34f}, 6.2f, 3f);
        g.fillPoly(new float[]{28f,40f,23f,34f,33f,34f});
            break;
        }
    }

    /** 绘制辅助:40x55 设计空间 -> 目标矩形(等比缩放居中)。 */
    private static final class G {
        private final Canvas cv;
        private final Paint paint;
        private final float ox, oy, sc;

        G(Canvas cv, Paint paint, float left, float top, float w, float h) {
            this.cv = cv;
            this.paint = paint;
            // 40x55 -> w,h 等比缩放居中
            float sc = Math.min(w / 40f, h / 55f);
            this.sc = sc;
            this.ox = left + (w - 40f * sc) / 2f;
            this.oy = top + (h - 55f * sc) / 2f;
        }

        private float X(float x) { return ox + x * sc; }
        private float Y(float y) { return oy + y * sc; }
        private float L(float v) { return v * sc; }

        void strokePoly(float[] pts, float width, float radius) {
            // 圆角折线:相邻段间二次贝塞尔(与位图版 rounded_samples 同构)
            Path path = new Path();
            int n = pts.length / 2;
            if (n == 2) {
                path.moveTo(X(pts[0]), Y(pts[1]));
                path.lineTo(X(pts[2]), Y(pts[3]));
            } else {
                float[][] P = new float[n][2];
                for (int i = 0; i < n; i++) { P[i][0] = X(pts[i*2]); P[i][1] = Y(pts[i*2+1]); }
                path.moveTo(P[0][0], P[0][1]);
                for (int i = 1; i < n - 1; i++) {
                    float[] a = P[i-1], b = P[i], c2 = P[i+1];
                    float d1x = b[0]-a[0], d1y = b[1]-a[1];
                    float d2x = c2[0]-b[0], d2y = c2[1]-b[1];
                    float l1 = (float) Math.hypot(d1x, d1y), l2 = (float) Math.hypot(d2x, d2y);
                    float rr = Math.min(radius * sc, Math.min(l1 / 2.2f, l2 / 2.2f));
                    if (l1 < 0.001f || l2 < 0.001f) continue;
                    float u1x = d1x/l1, u1y = d1y/l1, u2x = d2x/l2, u2y = d2y/l2;
                    float ax = b[0]-u1x*rr, ay = b[1]-u1y*rr;
                    float bx = b[0]+u2x*rr, by = b[1]+u2y*rr;
                    path.lineTo(ax, ay);
                    path.quadTo(b[0], b[1], bx, by);
                }
                path.lineTo(P[n-1][0], P[n-1][1]);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(L(width));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            cv.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        void fillPoly(float[] pts) {
            Path path = new Path();
            path.moveTo(X(pts[0]), Y(pts[1]));
            for (int i = 1; i < pts.length / 2; i++) path.lineTo(X(pts[i*2]), Y(pts[i*2+1]));
            path.close();
            cv.drawPath(path, paint);
        }

        void fillOval(float x0, float y0, float x1, float y1) {
            android.graphics.RectF r = new android.graphics.RectF(X(x0), Y(y0), X(x1), Y(y1));
            cv.drawOval(r, paint);
        }

        void fillRoundRect(float x0, float y0, float x1, float y1, float radius) {
            android.graphics.RectF r = new android.graphics.RectF(X(x0), Y(y0), X(x1), Y(y1));
            cv.drawRoundRect(r, L(radius), L(radius), paint);
        }

        void text(String s, float x, float y, float size) {
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(paint.getColor());
            tp.setTextSize(L(size));
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTypeface(Typeface.DEFAULT_BOLD);
            float baseline = Y(y) - (tp.descent() + tp.ascent()) / 2f;
            cv.drawText(s, X(x), baseline, tp);
        }
    }
}
