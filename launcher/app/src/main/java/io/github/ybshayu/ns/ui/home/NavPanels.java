package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.view.Gravity;
import android.widget.FrameLayout;

import io.github.ybshayu.ns.data.DataHub;
import io.github.ybshayu.ns.ui.Ui;

/**
 * 信息页式信息主页 = 左上「时钟 / 天气」槽位 + 导航卡。
 *
 * <p>v2.3.0 起导航区（红绿灯 / 大导航条 / 电子眼卡 / 车道卡）抽到 {@link NavZone}。
 * <p>v1.0.5：导航卡从信息页搬到卡片主页（两页版式互换），左上角天气/时钟槽位抽成
 * {@link WeatherClockBox}，两页各挂一份。
 */
public class NavPanels extends FrameLayout {

    public interface Listener {
        void onOpenNav();
    }

    /* ---------- 参考桌面原始坐标（1920×1080 空间）→ 本项目（×2/3） ---------- */
    private static final float S = 2f / 3f;
    private static final int TOP = 60;
    private static final int LEFT_X = (int) (40 * S);              // 27
    /** v1.1.0：导航卡的纵向起点，与原来 NavZone 的大导航条一致（y68）。 */
    private static final int NAV_Y = TOP + (int) (12 * S);         // 68

    /** v1.0.5：卡片主页不再保留天气/时钟兜底块（用户要求：同一个天只在信息页露一份），
     * 这里只剩导航卡。 */
    private final NavZone zone;
    /** v1.1.0：竖向导航卡。 */
    private final NavInfoCard navCard;

    public NavPanels(Context c) {
        super(c);

        /* NavZone 仍然保留，但**不加入视图树**——只用它那套「进入看内容、退出看车动」
         * 的可见性状态机与门控逻辑，版式由 NavInfoCard 自己画。 */
        zone = new NavZone(c);
        navCard = new NavInfoCard(c);
        navCard.setVisibility(GONE);

        addView(navCard, Ui.flpm(NavInfoCard.CARD_W, LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START, LEFT_X, NAV_Y, 0, 0));
    }

    public void setListener(final Listener l) {
        zone.setListener(new NavZone.Listener() {
            public void onOpenNav() {
                if (l != null) l.onOpenNav();
            }
        });
        navCard.setListener(new NavInfoCard.Listener() {
            public void onOpenNav() {
                if (l != null) l.onOpenNav();
            }
        });
    }

    /** v2.3.0：导航区整体委托给 {@link NavZone}；v1.1.0 起用 NavInfoCard 画。 */
    public void updateNav(DataHub hub) {
        zone.updateNav(hub);
        navCard.update(hub, zone.lastVisibility());
    }

    /** v2.5.0：导航区大字跟随壁纸亮暗切深浅。 */
    public void setNavTextLight(boolean light) {
        zone.setTextLight(light);
    }

    /** v2.4.4：设置页「卡片主页显示导航信息」开关。 */
    public void setNavInfoEnabled(boolean on) {
        zone.setUserEnabled(on);
        navCard.setNavEnabled(on);
    }

    /** v1.0.5：设置页「导航卡不透明度」。 */
    public void applyNavAlpha() {
        navCard.applyNavAlpha();
        zone.applyNavAlpha();
    }
}