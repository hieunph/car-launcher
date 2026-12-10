package vn.tx8.home;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.animation.PathInterpolator;

/** Short, finite UI transitions. Never animates telemetry or the native app surface. */
public final class UiMotion {
    private UiMotion() {}
    public static boolean enabled(Context context) {
        return ValueAnimator.areAnimatorsEnabled()
            && !context.getSharedPreferences("tx8_home", 0).getBoolean("reduce_motion", false);
    }
    public static void press(View view, float scale) {
        if (!enabled(view.getContext())) {
            view.setStateListAnimator(null);
            view.setScaleX(1f);view.setScaleY(1f);
            return;
        }
        StateListAnimator states = new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed, android.R.attr.state_enabled}, scale(view, scale, 90));
        states.addState(new int[]{}, scale(view, 1f, 160));
        view.setStateListAnimator(states);
    }
    private static AnimatorSet scale(View view, float value, long duration) {
        AnimatorSet animation = new AnimatorSet();
        animation.playTogether(ObjectAnimator.ofFloat(view, View.SCALE_X, value), ObjectAnimator.ofFloat(view, View.SCALE_Y, value));
        animation.setDuration(duration);
        animation.setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f));
        return animation;
    }
    public static void feedback(View view, ThemePalette theme, int radius, float scale) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radius * view.getResources().getDisplayMetrics().density);
        int ripple = Color.argb(theme.light ? 30 : 48, Color.red(theme.accent), Color.green(theme.accent), Color.blue(theme.accent));
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(ripple), null, mask));
        view.setFocusable(true);
        press(view, scale);
    }
    public static void enter(View view, long delay) {
        if (!enabled(view.getContext())) return;
        view.setAlpha(0f);
        view.setTranslationY(8 * view.getResources().getDisplayMetrics().density);
        view.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(220)
            .setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f)).start();
    }
    public static void finishEntrance(View view) {
        view.animate().cancel();
        view.setAlpha(1f);
        view.setTranslationY(0f);
    }
}
