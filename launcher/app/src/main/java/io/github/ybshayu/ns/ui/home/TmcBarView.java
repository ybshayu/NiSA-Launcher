package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import io.github.ybshayu.ns.ui.Palette;

/**
 * 路况条（v1.7.4，对齐 参考桌面 的 TmcBarView）。
 *
 * <p>13011 TMC 各段按比例画成一条彩色带。**状态语义按高德自己的定义**：
 * <pre>
 *   status 0 = 未知 → 灰
 *          1 = 畅通 → 绿
 *          2 = 缓行 → 琥珀
 *          3 = 拥堵 → 红
 *          4 = 严重拥堵 → 深红 #8B1A1A
 * </pre>
 * 依据：高德车机版资源 array/trafficInfoAttr = ["未知状态","畅通","有缓行","有拥堵","严重拥堵"]
 * （5 项正好是 status 0..4）；参考桌面的六色表 0蓝/1绿/2黄/3橙/4玫红 也一致。
 * ⚠️ v1.7.3–v1.9.10 曾按参考桌面写成 1=缓行/2=拥堵，**整体错了一位**，v1.9.11 已纠正。
 *
 * <p>条子下方还有一行提示文字（参考桌面的 tmcTip）：`剩余距离 · 前方拥堵`。
 * 条子按 参考桌面的做法**顶部对齐**（barH = 高度 40%），提示文字贴底居中。
 */
public class TmcBarView extends android.view.View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    private boolean visible;
    private int[] states = new int[0];
    private float[] ratios = new float[0];
    private String tip = "";
    /** v1.0.5：只画彩色带（文字由外部单独一行承载），条子垂直居中且撑满。 */
    private boolean barOnly;

    public TmcBarView(Context c) {
        super(c);
    }

    public void setBarOnly(boolean b) {
        this.barOnly = b;
        invalidate();
    }

    /** ratios 会被归一化到和为 1；tip 为条子下方的说明（可空）。 */
    public void setSegments(int[] st, float[] ra, String tipText) {
        this.states = st == null ? new int[0] : st.clone();
        float[] in = ra == null ? new float[0] : ra.clone();
        float sum = 0f;
        for (float f : in) sum += Math.max(0.01f, f);
        this.ratios = new float[in.length];
        for (int i = 0; i < in.length; i++) this.ratios[i] = Math.max(0.01f, in[i]) / sum;
        this.tip = tipText == null ? "" : tipText;
        visible = this.states.length > 0;
        invalidate();
    }

    public void hide() {
        visible = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!visible) return;
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        // 参考桌面：条子占高度 40%，顶部对齐，段与段之间留 2px 缝
        float barH = Math.max(8f, h * 0.40f);
        float barTop = barOnly ? (h - barH) / 2f : 0f;
        float x = 0f;
        int n = Math.min(states.length, ratios.length);
        for (int i = 0; i < n; i++) {
            float segW = w * ratios[i];
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(colorFor(states[i]));
            paint.setAlpha(220);
            r.set(x, barTop, x + segW - 2f, barTop + barH);
            canvas.drawRoundRect(r, barH / 2f, barH / 2f, paint);
            x += segW;
        }
        paint.setAlpha(255);

        // 参考桌面：条子下方一行提示（居中、贴底）
        if (!barOnly && tip.length() > 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(Math.max(11f, h * 0.44f));
            paint.setColor(Palette.TX);
            paint.setAlpha(180);
            canvas.drawText(tip, w / 2f, h * 0.96f, paint);
            paint.setAlpha(255);
        }
    }

    /** 高德语义：0未知 灰 / 1畅通 绿 / 2缓行 琥珀 / 3拥堵 红 / 4严重 深红。 */
    private static int colorFor(int state) {
        switch (state) {
            case 1: return Palette.GRN;
            case 2: return Palette.AMB;
            case 3: return Palette.RED;
            case 4: return 0xFF8B1A1A;
            default: return 0xFF9AA4B2;   // 未知/无数据
        }
    }
}
