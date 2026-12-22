package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * 1.5.54: pulsing orange (or Anis blue) equalizer bars flanking the logo on Home,
 * drawn in code and animated with a gentle sine wave.
 */
public class LogoEqView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int baseColor = 0xE0FF8A2B;
    private long startMs = 0L;
    private boolean running = false;
    private float amp = 0f;

    public LogoEqView(Context c) { super(c); }

    public void setBarColor(int color) { baseColor = color; invalidate(); }

    /** 1.5.56: pulse only while audio is playing; static otherwise. */
    public void setRunning(boolean on) {
        if (running == on) return;
        running = on;
        if (on) startMs = System.currentTimeMillis();
        invalidate();
    }
    public boolean isRunning() { return running; }
    /** 1.5.59: current audio level (0..1) from the player Visualizer. */
    public void setAmplitude(float a) { amp = Math.max(0f, Math.min(1f, a)); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startMs = System.currentTimeMillis();
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        long t = running ? (System.currentTimeMillis() - startMs) : 0L;
        float phase = running ? ((t % 60000L) / 1000f * 2.4f) : 1.2f;
        if (!running) {
            // 1.5.58: asleep = a straight flat line on each side of the logo
            float th = Math.max(3f, h * 0.028f);
            float lineW = w * 0.16f;
            int a = (baseColor >>> 24) * 70 / 100;
            p.setColor((baseColor & 0x00FFFFFF) | (a << 24));
            float ly = (h - h * 0.02f) - th;
            r.set(w * (22f / 1200f), ly, w * (22f / 1200f) + lineW, ly + th);
            c.drawRoundRect(r, th / 2f, th / 2f, p);
            r.set(w - w * (22f / 1200f) - lineW, ly, w - w * (22f / 1200f), ly + th);
            c.drawRoundRect(r, th / 2f, th / 2f, p);
            return;
        }
        float barW = w * (12f / 1200f), gap = w * (10f / 1200f);
        // 1.5.66: bars follow the real audio level (decoded PCM RMS), with a light shimmer
        float energy = Math.min(1f, amp * 4.0f);
        int n = 10;
        float baseY = h - h * 0.02f;
        float maxH = h * 0.86f;
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < n; i++) {
                float shape = 0.34f + 0.66f * (((i * 7 + 3 + side * 4) % 11) / 10f);
                if (i == 2 || i == 4 || i == 6) shape = 1f;
                float shimmer = 0.82f + 0.18f * (float) Math.sin(phase * 2.2f + i * 0.9f + side * 1.7f);
                float pulse = energy * shimmer;
                float bh = Math.max(h * 0.06f, maxH * shape * pulse);
                float x = side == 0
                        ? w * (22f / 1200f) + i * (barW + gap)
                        : w - w * (22f / 1200f) - (i + 1) * barW - i * gap;
                int a = (baseColor >>> 24) * (i % 3 == 0 ? 100 : 80) / 100;
                p.setColor((baseColor & 0x00FFFFFF) | (a << 24));
                r.set(x, baseY - bh, x + barW, baseY);
                c.drawRoundRect(r, barW / 2f, barW / 2f, p);
            }
        }
        if (running) postInvalidateOnAnimation();
    }
}
