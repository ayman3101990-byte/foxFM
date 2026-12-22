package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.view.View;

/** Animated orange bars shown while a channel is playing.
 *  Playback indicator only - not a real audio analysis. */
public class WaveView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler h = new Handler();
    private int glowColor = 0;
    private boolean gradient;
    private android.graphics.Shader shader;
    private boolean running;
    private long t0;
    private int bars = 24;
    private final RectF r = new RectF();

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
            if (running) h.postDelayed(this, 90);
        }
    };

    public WaveView(Context c) {
        super(c);
        paint.setColor(0xFFE8732A);
    }

    public void setColor(int color) { gradient = false; paint.setColor(color); rebuildShader(); invalidate(); }
    /** 1.41: bright top / deep bottom gradient with a soft orange glow (reference waveforms). */
    public void setGradient(int topColor, int bottomColor, int glowColor) {
        gradient = true;
        this.glowColor = glowColor;
        this.topColor = topColor;
        this.bottomColor = bottomColor;
        rebuildShader();
        invalidate();
    }
    private int topColor = 0xFFFFB055, bottomColor = 0xFFFF6A00;

    private void rebuildShader() {
        if (gradient && getHeight() > 0) {
            shader = new android.graphics.LinearGradient(0, getHeight(), 0, 0,
                    new int[]{bottomColor, topColor}, null, android.graphics.Shader.TileMode.CLAMP);
        } else {
            shader = null;
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildShader();
    }
    public void setBars(int n) { bars = n; invalidate(); }

    public void setRunning(boolean on) {
        if (on == running) return;
        running = on;
        if (on) { t0 = System.currentTimeMillis(); h.post(tick); }
        else { h.removeCallbacks(tick); invalidate(); }
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), hgt = getHeight();
        if (w <= 0 || hgt <= 0) return;
        float slot = w / (float) bars;
        float bw = slot * 0.52f;
        double t = (System.currentTimeMillis() - t0) / 1000.0;
        int baseColor = paint.getColor();
        paint.setShader(shader);
        for (int i = 0; i < bars; i++) {
            double frac;
            if (running) {
                frac = 0.25 + 0.65 * Math.abs(Math.sin(i * 1.7 + t * 5.0) * 0.6
                        + Math.sin(i * 0.9 - t * 3.2) * 0.4);
            } else {
                frac = 0.18 + 0.14 * Math.abs(Math.sin(i * 1.3));
            }
            float bh = (float) (hgt * frac);
            float cx = slot * i + (slot - bw) / 2f;
            r.set(cx, hgt - bh, cx + bw, hgt);
            if (gradient && glowColor != 0) {
                paint.setAlpha(70);
                c.drawRoundRect(cx - bw * 0.35f, hgt - bh - 1f, cx + bw * 1.35f, hgt,
                        bw, bw, paint);
                paint.setAlpha(255);
            }
            c.drawRoundRect(r, bw / 2f, bw / 2f, paint);
        }
        if (!gradient) paint.setColor(baseColor);
    }
}
