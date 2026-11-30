package io.github.ybshayu.ns;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Day/night theme state, driven by the HSAE ACTION_DAY_NIGHT_MODE broadcast.
 *
 * API 19 has no runtime theme switching, so the UI subscribes here and swaps
 * colors/drawables manually when the mode flips (M1 will wire every page).
 */
public final class ThemeState {

    public interface Listener {
        void onThemeChanged(boolean night);
    }

    private static boolean sNight = false;
    private static final CopyOnWriteArrayList<Listener> LISTENERS =
            new CopyOnWriteArrayList<Listener>();

    /**
     * v3.3.3: listeners mutate the view tree, so the notification has to land
     * on the main thread. The light-driven path arrives on a binder thread and
     * used to call straight into applyAll(), where the first View mutation
     * threw CalledFromWrongThreadException - silently swallowed by the catch
     * below, so the whole day/night refresh (wallpaper included) never ran.
     */
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ThemeState() {
    }

    public static boolean isNight() {
        return sNight;
    }

    /** v3.1.0: manual toggle from the home brand button; sticks until the
     *  real day/night signal changes (SettingsProvider dedups by lastIndex). */
    public static void toggleNight() {
        setNight(!sNight);
    }

    public static void setNight(final boolean night) {
        synchronized (ThemeState.class) {
            if (sNight == night) return;
            sNight = night;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dispatch(night);
        } else {
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    dispatch(night);
                }
            });
        }
    }

    private static void dispatch(boolean night) {
        for (Listener l : LISTENERS) {
            try {
                l.onThemeChanged(night);
            } catch (Throwable t) {
                // v3.3.3: at least leave a trace - swallowing this silently is
                // what hid the wallpaper-refresh bug for two releases
                android.util.Log.e("ThemeState", "onThemeChanged failed", t);
            }
        }
    }

    public static void addListener(Listener l) {
        if (l != null) LISTENERS.addIfAbsent(l);
    }

    public static void removeListener(Listener l) {
        if (l != null) LISTENERS.remove(l);
    }
}
