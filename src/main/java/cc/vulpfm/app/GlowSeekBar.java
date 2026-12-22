package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * 1.41: volume slider drawn in code: dark track, glowing orange filled part and a white
 * thumb with an orange ring, matching the reference artwork. No external library.
 */
public class GlowSeekBar extends View {

    public interface OnVolumeChange { void onVolume(float v); }

    private int colFrom = 0xFFFF5A00, colTo = 0xFFFF9A2E, colRing = 0xFFFF7A00;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbRing = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float progress = 1f;
    private float downY, lastX;
    private boolean dragging;
    private int slop;
    private int padPx;
    private OnVolumeChange listener;

    public GlowSeekBar(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        padPx = dp(12);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setStyle(Paint.Style.STROKE);
        fillPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        thumb.setStyle(Paint.Style.FILL);
        thumbRing.setStyle(Paint.Style.STROKE);
        setClickable(true);
    }

    private int dp(float v) {
        return Ui.dp(getContext(), v);
    }

    public void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    public void setOnVolumeChange(OnVolumeChange l) { listener = l; }

    /** 1.5.15: per-bar accent (Anis uses blue instead of the default orange). */
    void setAccent(int from, int to, int ring) {
        colFrom = from; colTo = to; colRing = ring;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cy = h / 2f;
        float x1 = padPx, x2 = w - padPx;
        float trackH = dp(4.5f);
        float ty = Math.min(1f, trackH / 2f);

        // unfilled track
        track.setColor(0xFF2E2E2E);
        track.setStrokeWidth(trackH);
        c.drawLine(x1, cy, x2, cy, track);

        float tx = x1 + (x2 - x1) * progress;
        if (tx > x1 + 1) {
            descGlow(c, x1, cy, tx);
            fillPaint.setStrokeWidth(trackH);
            fillPaint.setShader(new LinearGradient(x1, 0, x2, 0,
                    new int[]{colFrom, colTo}, null, Shader.TileMode.CLAMP));
            c.drawLine(x1, cy, tx, cy, fillPaint);
        }

        // thumb: soft orange halo, white body, orange ring
        float tr = dp(7.5f);
        glowPaint.setShader(new RadialGradient(tx, cy, tr * 2.1f,
                new int[]{(colRing & 0x00FFFFFF) | 0x88000000, (colRing & 0x00FFFFFF) | 0x22000000, 0x00000000}, new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(tx, cy, tr * 2.1f, glowPaint);
        thumb.setColor(0xFFF5F5F5);
        c.drawCircle(tx, cy, tr, thumb);
        thumbRing.setColor(colRing);
        thumbRing.setStrokeWidth(dp(1.6f));
        c.drawCircle(tx, cy, tr, thumbRing);
    }

    private void descGlow(Canvas c, float x1, float cy, float tx) {
        glowPaint.setShader(new LinearGradient(x1, 0, tx, 0,
                new int[]{(colRing & 0x00FFFFFF) | 0x66000000, (colRing & 0x00FFFFFF) | 0x99000000}, null, Shader.TileMode.CLAMP));
        glowPaint.setStrokeWidth(dp(11f));
        c.drawLine(x1, cy, tx, cy, glowPaint);
        glowPaint.setShader(null);
    }

    private void setFromX(float x) {
        float x1 = padPx, x2 = getWidth() - padPx;
        float p = (x - x1) / Math.max(1f, x2 - x1);
        p = Math.max(0f, Math.min(1f, p));
        if (p != progress) {
            progress = p;
            invalidate();
            if (listener != null) listener.onVolume(progress);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                lastX = e.getX();
                downY = e.getY();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                setFromX(e.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    lastX = e.getX();
                    setFromX(e.getX());
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
        }
        return super.onTouchEvent(e);
    }
}
