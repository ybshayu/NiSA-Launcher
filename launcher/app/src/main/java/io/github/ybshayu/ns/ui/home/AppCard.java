package io.github.ybshayu.ns.ui.home;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.ybshayu.ns.data.AppRepo;
import io.github.ybshayu.ns.data.Prefs;
import io.github.ybshayu.ns.ui.IconPaths;
import io.github.ybshayu.ns.ui.IconView;
import io.github.ybshayu.ns.ui.Palette;
import io.github.ybshayu.ns.ui.Ui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 应用卡（规范 §7）：横向滑动浏览应用，点"全部 ›"进抽屉。
 *
 * 排序对齐 参考桌面 的 Dock 图钉：用户在应用页长按「设为常用」的应用排在最前
 * （按固定顺序），其余跟随。没固定过就用规范 §12 的四个核心应用打头。
 */
public class AppCard extends FrameLayout implements AppRepo.Listener {

    public interface Listener {
        void onAll();
        void onApp(AppRepo.Entry e);
    }

    /** 没固定过时的默认打头应用（规范 §12 里的核心四个）。 */
    private static final String[] DEFAULT_FAV = {
            "com.autonavi.amapauto", "cn.kuwo.kwmusiccar",
            "com.iflytek.cutefly.speechclient", "com.hsae.d531mc.airconditioner"};

    private final LinearLayout strip;
    /** 应用条的横向滚动容器——v2.9.2 翻页手势让路要用它判定"能不能继续滑"。 */
    private final HorizontalScrollView hs;
    private final AppRepo repo;
    private final Prefs prefs;

    private Listener listener;

    public AppCard(Context c, AppRepo repo, Prefs prefs) {
        super(c);
        this.repo = repo;
        this.prefs = prefs;
        setBackground(Ui.cardTagged(this));
        setPadding(20, 16, 20, 16);

        LinearLayout col = Ui.col(c);
        addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        /* v2.0.0：按用户要求去掉“应用”标题行（含“常用 · 全部 ›”文字区），
         * 应用抽屉入口仍在底部 Dock 的“应用”按钮。 */

        hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(OVER_SCROLL_NEVER);
        strip = Ui.row(c);
        strip.setPadding(0, 2, 0, 2);
        hs.addView(strip, new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        strip.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(hs, Ui.lpm(LayoutParams.MATCH_PARENT, 0, 1f, 0, 10, 0, 0));

        repo.addListener(this);
        build();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /**
     * v2.9.2：触点是否落在应用条上、且**还有继续横滑的余地**。
     *
     * <p>HomeActivity 的翻页手势在 dispatchTouchEvent 全屏监听，应用条里滑 app
     * 的同一份手势横位移一超 10% 屏宽就被它吃掉翻页——用户实测"明明在选 app
     * 却翻页了"。这里给手势让路：</p>
     * <ul>
     *   <li>落点在应用条内 + 往左滑（看右边的 app）且右侧还有内容 → 让路；</li>
     *   <li>落点在应用条内 + 往右滑且左侧还有内容 → 让路；</li>
     *   <li>已经滑到尽头再继续往同方向滑 → 不让路，翻页手势照常接管
     *       （贴边再滑就是想翻页，两个动作不打架）。</li>
     * </ul>
     *
     * @param rawX 触点绝对坐标（dispatchTouchEvent 里的 ev.getRawX()）
     * @param dir  滑动方向：-1 = 往左滑（内容右移），+1 = 往右滑
     */
    public boolean canSwipeAppsAt(float rawX, int dir) {
        android.graphics.Rect r = new android.graphics.Rect();
        if (!hs.getGlobalVisibleRect(r)) return false;
        /* 只判横坐标：应用条是全宽条带，触点在哪一行都算（y 不能传 0——
         * Rect.contains 要求 y 也在界内，条带 top≈765，传 0 永远 false，
         * 让路就废了，首装实测踩到）。 */
        if (rawX < r.left || rawX > r.right) return false;
        if (dir < 0) return hs.canScrollHorizontally(1);   // 还有右边内容可看
        if (dir > 0) return hs.canScrollHorizontally(-1);  // 还有左边内容可看
        return false;
    }

    @Override
    public void onAppsChanged() {
        build();
    }

    /** 常用列表变了（应用页改了图钉）时刷新。 */
    public void refresh() {
        build();
    }

    private void build() {
        strip.removeAllViews();
        Context c = getContext();

        List<AppRepo.Entry> all = repo.apps();
        ArrayList<String> fav = prefs != null ? prefs.getFavApps() : new ArrayList<String>();
        boolean userPinned = !fav.isEmpty();
        String[] favOrder = userPinned ? fav.toArray(new String[0]) : DEFAULT_FAV;

        Set<String> used = new HashSet<String>();
        // 常用在前，按固定顺序
        for (String pkg : favOrder) {
            for (AppRepo.Entry e : all) {
                if (e.pkg.equals(pkg) && used.add(pkg)) {
                    strip.addView(item(c, e, true));
                    break;
                }
            }
        }
        // 其余跟随
        int rest = 0;
        for (AppRepo.Entry e : all) {
            if (used.contains(e.pkg)) continue;
            strip.addView(item(c, e, false));
            rest++;
        }

    }

    private View item(Context c, final AppRepo.Entry e, boolean fav) {
        LinearLayout box = Ui.col(c);
        box.setGravity(Gravity.CENTER);
        box.setPadding(4, 10, 4, 10);
        box.setMinimumWidth(108);
        box.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (listener != null) listener.onApp(e);
            }
        });

        FrameLayout iconWrap = Ui.frame(c);
        Drawable sysIcon = repo.iconOf(e);
        if (sysIcon != null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(sysIcon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iconWrap.addView(iv, Ui.flpm(62, 62, Gravity.CENTER, 0, 0, 0, 0));
        } else {
            IconView iv = Ui.icon(c, e.iconPath != null ? e.iconPath : IconPaths.GRID, 46, Palette.TX);
            iconWrap.addView(iv, Ui.flGravity(62, 62, Gravity.CENTER));
        }
        box.addView(iconWrap, Ui.lp(72, 72));

        TextView t = Ui.text(c, e.label, 12, Palette.TX, fav);
        t.setAlpha(fav ? 0.9f : 0.65f);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(t, Ui.lpm(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 0, 0, 9, 0, 0));
        return box;
    }
}
