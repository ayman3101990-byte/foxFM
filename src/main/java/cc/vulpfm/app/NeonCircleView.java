package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.widget.FrameLayout;

/**
 * 1.41: circular button/backdrop with neon ring and glow, drawn in code. Children (the icon)
 * sit centred in the circle body; the glow is kept inside the view padding.
 */
public class NeonCircleView extends FrameLayout {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int fillTop = 0xFF1A1511, fillBottom = 0xFF070706;
    private int ringColor = 0xFFB35A1F;
    private int glowColor = 0xFFFF6A00;
    private float ringW;
    private float glowPx;
    private float glowAlpha = 0.35f;
    private int inset;

    public NeonCircleView(Context c) {
        super(c);
        setWillNotDraw(false);
        fill.setStyle(Paint.Style.FILL);
        glow.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
    }

    public void setStyle(int top, int bottom, int ringColor, float ringDp,
                         int glowColor, float glowDp, float alpha) {
        float dens = Ui.density(getContext());
        this.fillTop = top;
        this.fillBottom = bottom;
        this.ringColor = ringColor;
        this.ringW = ringDp * dens;
        this.glowColor = glowColor;
        this.glowPx = glowDp * dens;
        this.glowAlpha = Math.max(0f, Math.min(1f, alpha));
        this.inset = Math.round(Math.max(this.glowPx, this.ringW / 2f));
        setPadding(inset, inset, inset, inset);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f, cy = h / 2f;
        float rad = Math.min(w, h) / 2f - inset;
        if (rad <= 1) return;

        if (glowPx > 0 && glowAlpha > 0) {
            int steps = 7;
            for (int i = steps; i >= 1; i--) {
                float f = i / (float) steps;
                float gr = rad + glowPx * f;
                glow.setColor(glowColor);
                float a = glowAlpha * (1f - f) * (1f - f * 0.7f);
                glow.setAlpha((int) (255 * Math.max(0f, Math.min(1f, a))));
                c.drawCircle(cx, cy, gr, glow);
            }
        }

        fill.setShader(new RadialGradient(cx, cy - rad * 0.35f, rad * 1.7f,
                new int[]{fillTop, fillBottom}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rad, fill);
        if (ringW > 0) {
            ring.setColor(ringColor);
            ring.setStrokeWidth(ringW);
            c.drawCircle(cx, cy, rad - ringW / 2f, ring);
        }
    }
}
