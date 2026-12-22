package cc.vulpfm.app;

import android.content.Context;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.widget.TextView;

/**
 * 1.45: proportional scaling (نظرية النسب والتناسب) for the whole app.
 *
 * Every dp, sp, corner radius, spacing and icon size is multiplied by one factor derived
 * from the screen's dp width and height, so the same layout keeps its proportions on
 * small and large phones alike. The reference design is 360dp x 640dp; the factor is
 * clamped to [0.85, 1.30] so the existing design is never broken.
 *
 * Density is still respected: dp = value * density * factor and text = sp * scaledDensity * factor.
 */
final class Ui {
    private static final float REF_W_DP = 360f;
    private static final float MIN_SCALE = 0.85f;
    private static final float PHONE_MAX = 1.15f;
    private static final float TABLET_MAX = 1.60f;

    private static int cw = -1, ch = -1;
    private static float cd = -1f, cf = 1f;

    private Ui() {}

    /** Screen proportion factor: min(widthDp/360, heightDp/640), clamped to 0.85..1.30. */
    static float scale(Context c) {
        if (c == null) return 1f;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        if (dm == null || dm.density <= 0f || dm.widthPixels <= 0 || dm.heightPixels <= 0) return 1f;
        if (dm.widthPixels == cw && dm.heightPixels == ch && dm.density == cd) return cf;
        // 1.5.55: safe width-based factor — phones 0.85..1.15, tablets up to 1.60.
        float wDp = dm.widthPixels / dm.density;
        float f = wDp / REF_W_DP;
        float max = wDp >= 600f ? TABLET_MAX : PHONE_MAX;
        float min = wDp >= 600f ? 1.0f : MIN_SCALE;
        if (f < min) f = min;
        if (f > max) f = max;
        cw = dm.widthPixels; ch = dm.heightPixels; cd = dm.density; cf = f;
        return f;
    }

    /** Density already multiplied by the screen factor, for custom views that paint in px. */
    static float density(Context c) {
        if (c == null) return 1f;
        return c.getResources().getDisplayMetrics().density * scale(c);
    }

    static float dpF(Context c, float v) {
        if (c == null) return v;
        return v * density(c);
    }

    static int dp(Context c, float v) {
        return Math.round(dpF(c, v));
    }

    /** Pixel size for a text value given in sp. */
    static float sp(Context c, float sp) {
        if (c == null) return sp;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return sp * dm.scaledDensity * scale(c);
    }

    /** Applies an sp value through the app's proportional scale. */
    static void textSize(TextView t, float sp) {
        if (t == null) return;
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(t.getContext(), sp));
    }

    /** sp value in pixels, rounded, for APIs that take integer px. */
    static int spPx(Context c, float sp) {
        return Math.round(sp(c, sp));
    }
}
