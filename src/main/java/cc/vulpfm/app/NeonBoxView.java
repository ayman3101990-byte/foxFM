package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.widget.FrameLayout;

/**
 * 1.41: rounded container drawn in code with a soft neon glow, vertical gradient fill and a
 * thin border, used for the new Fox FM cards, panels and buttons. The glow lives in the view's
 * padding, so children stay inside the card body. No external library.
 */
public class NeonBoxView extends FrameLayout {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF tmp = new RectF();

    private float radius;
    private float borderW;
    private float glowPx;
    private int fillTop = 0xFF111111, fillBottom = 0xFF080808;
    private int borderColor = 0xFF3A2A1E;
    private int glowColor = 0xFFFF6A00;
    private float glowAlpha = 0.25f;
    private int inset;

    public NeonBoxView(Context c) {
        super(c);
        setWillNotDraw(false);
        fill.setStyle(Paint.Style.FILL);
        glow.setStyle(Paint.Style.STROKE);
        border.setStyle(Paint.Style.STROKE);
    }

    /**
     * @param radiusDp corner radius
     * @param top      gradient start color (top)
     * @param bottom   gradient end color (bottom)
     * @param border   border color
     * @param borderDp border width in dp (0 hides it)
     * @param glow     glow color
     * @param glowDp   glow reach in dp (0 hides it)
     * @param alpha    glow strength 0..1
     */
    public void setStyle(float radiusDp, int top, int bottom, int border,
                         float borderDp, int glowColor, float glowDp, float alpha) {
        float dens = Ui.density(getContext());
        this.radius = radiusDp * dens;
        this.fillTop = top;
        this.fillBottom = bottom;
        this.borderColor = border;
        this.borderW = borderDp * dens;
        this.glowColor = glowColor;
        this.glowPx = glowDp * dens;
        this.glowAlpha = Math.max(0f, Math.min(1f, alpha));
        this.inset = Math.round(Math.max(this.glowPx, this.borderW / 2f));
        setPadding(inset, inset, inset, inset);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float l = inset, t = inset, r = w - inset, b = h - inset;
        if (r - l < 2 || b - t < 2) return;
        rect.set(l, t, r, b);
        float rad = Math.min(radius, Math.min(r - l, b - t) / 2f);

        if (glowPx > 0 && glowAlpha > 0) {
            int steps = 6;
            for (int i = 1; i <= steps; i++) {
                float f = i / (float) steps;
                float g = glowPx * f;
                tmp.set(rect.left - g, rect.top - g, rect.right + g, rect.bottom + g);
                glow.setColor(glowColor);
                float a = glowAlpha * (1f - f) * (1f - f) * 1.15f;
                glow.setAlpha((int) (255 * Math.max(0f, Math.min(1f, a))));
                glow.setStrokeWidth(Math.max(1f, glowPx / steps * 1.5f));
                c.drawRoundRect(tmp, rad + g, rad + g, glow);
            }
        }

        fill.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                fillBottom == fillTop ? new int[]{fillTop, fillTop} : new int[]{fillTop, fillBottom},
                null, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, rad, rad, fill);
        if (borderW > 0) {
            border.setColor(borderColor);
            border.setStrokeWidth(borderW);
            c.drawRoundRect(rect, rad, rad, border);
        }
    }
}
