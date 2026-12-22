package cc.vulpfm.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 1.41 / 1.5.53: home background following the reference artwork — warm cream (dark charcoal at
 * night) with orange glows, diagonal orange light bands at the top corners, a faint sunburst and
 * the equalizer skyline on both sides. Drawn in code (no bitmap), scales to every screen size.
 */
public class HomeBackdropDrawable extends Drawable {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final boolean dark;
    private final boolean blue;

    public HomeBackdropDrawable(boolean dark) { this(dark, false); }

    /** 1.5.02: blue-neon variant for the AnisFM tab (same artwork, Anis identity). */
    public HomeBackdropDrawable(boolean dark, boolean blue) {
        this.dark = dark;
        this.blue = blue;
    }

    @Override public void draw(Canvas c) {
        int w = getBounds().width();
        int h = getBounds().height();
        if (w <= 0 || h <= 0) return;
        float fw = w, fh = h;

        // 1) base gradient
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, 0, fh,
                blue ? (dark ? new int[]{0xFF050913, 0xFF04070F, 0xFF03060D, 0xFF07101F}
                            : new int[]{0xFFF4FAFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFEAF4FF})
                     : (dark ? new int[]{0xFF0B0806, 0xFF070707, 0xFF060606, 0xFF0C0805}
                             : new int[]{0xFFFFF6EF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFF4EC}),
                null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, fw, fh, p);

        // 2) radial glows (orange for Fox, blue neon for Anis)
        if (blue) {
            glow(c, fw * 0.50f, fh * 0.15f, fw * 0.82f,
                    dark ? 0x662FC6FF : 0x222F9BFF, dark ? 0x220A7BFF : 0x0A0A7BFF);
            glow(c, -fw * 0.08f, fh * 0.40f, fw * 0.62f,
                    dark ? 0x4A0A8CFF : 0x160A8CFF, 0x00000000);
            glow(c, fw * 1.08f, fh * 0.52f, fw * 0.62f,
                    dark ? 0x3A2FC6FF : 0x122F9BFF, 0x00000000);
            glow(c, fw * 0.50f, fh * 0.87f, fw * 0.95f,
                    dark ? 0x402FC6FF : 0x162F9BFF, 0x00000000);
        } else {
            glow(c, fw * 0.50f, fh * 0.15f, fw * 0.82f,
                    dark ? 0x66FF6A00 : 0x1EFF7A1F, dark ? 0x22FF5200 : 0x0CFF7A1F);
            glow(c, -fw * 0.08f, fh * 0.40f, fw * 0.62f,
                    dark ? 0x4AFF6A00 : 0x16FF7A1F, 0x00000000);
            glow(c, fw * 1.08f, fh * 0.52f, fw * 0.62f,
                    dark ? 0x3AFF6A00 : 0x12FF7A1F, 0x00000000);
            glow(c, fw * 0.50f, fh * 0.87f, fw * 0.95f,
                    dark ? 0x40FF6A00 : 0x16FF7A1F, 0x00000000);
        }

        // 3) faint sunburst rays from the top centre + diagonal corner bands
        drawRays(c, fw, fh);
        drawBands(c, fw, fh);

        // 5) light diagonal streaks (kept from 1.41)
        streak(c, -fw * 0.05f, fh * 0.12f, fw * 0.42f, fh * 0.015f, fw * 0.0019f);
        streak(c, fw * 1.05f, fh * 0.10f, fw * 0.58f, fh * 0.24f, fw * 0.0017f);
    }

    private void glow(Canvas c, float cx, float cy, float radius, int inner, int outer) {
        if ((inner >>> 24) == 0) return;
        p.setShader(new RadialGradient(cx, cy, radius,
                new int[]{inner, outer, 0x00000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius, p);
    }

    private int tint() {
        if (blue) return dark ? 0xFF2F9BFF : 0xFF2196F3;
        return dark ? 0xFFFF7A1F : 0xFFFF7A1F;
    }

    /** 1.5.53: soft sunburst rays fanning from the top centre. */
    private void drawRays(Canvas c, float fw, float fh) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        float ox = fw * 0.5f, oy = -fw * 0.05f;
        int rgb = tint() & 0x00FFFFFF;
        int baseA = dark ? 56 : 34;
        int count = 13;
        for (int i = 0; i < count; i++) {
            float t = (i - (count - 1) / 2f) / ((count - 1) / 2f);
            float ex = ox + t * fw * 0.95f;
            float ey = fw * (0.42f + 0.08f * (1f - Math.abs(t)));
            float w = (i % 2 == 0 ? 0.0055f : 0.0030f) * fw;
            int a = (int) (baseA * (0.55f + 0.45f * (1f - Math.abs(t))));
            p.setShader(new LinearGradient(ox, oy, ex, ey,
                    new int[]{(a << 24) | rgb, ((a * 40 / 100) << 24) | rgb, 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            p.setStrokeWidth(w * 2.4f);
            p.setAlpha(70);
            c.drawLine(ox, oy, ex, ey, p);
            p.setAlpha(255);
            p.setStrokeWidth(w);
            c.drawLine(ox, oy, ex, ey, p);
        }
        p.setShader(null);
    }

    /** 1.5.53: diagonal orange light bands across the top corners, as in the reference. */
    private void drawBands(Canvas c, float fw, float fh) {
        int rgb = tint() & 0x00FFFFFF;
        int a1 = dark ? 54 : 46;
        int a0 = dark ? 22 : 16;
        // top-left band
        band(c, fw, 0, 0, fw * 0.47f, fw * 0.095f, rgb, a1, a0, -1);
        // top-right band
        band(c, fw, fw, 0, fw * 0.53f, fw * 0.115f, rgb, a1, a0, 1);
        // soft lower corner bands
        band(c, fw, 0, fh * 0.52f, fw * 0.30f, fw * 0.095f, rgb, a0, 0, -1);
        band(c, fw, fw, fh * 0.54f, fw * 0.28f, fw * 0.09f, rgb, a0, 0, 1);
    }

    private void band(Canvas c, float fw, float cornerX, float y0, float lenX, float thick, int rgb, int aEdge, int aMid, int dir) {
        float ex = dir < 0 ? cornerX + lenX : cornerX - lenX;
        float ey = y0;
        int edge = (aEdge << 24) | rgb;
        p.setStyle(Paint.Style.FILL);
        path.reset();
        path.moveTo(cornerX, y0 - thick * 0.15f);
        path.lineTo(ex, Math.max(0, ey - thick * 0.5f));
        path.lineTo(ex, Math.max(0, ey + thick * 0.5f));
        path.lineTo(cornerX, y0 + thick * 0.95f);
        path.close();
        p.setShader(new LinearGradient(cornerX, y0 - fw * 0.02f, cornerX, y0 + thick * 1.1f,
                new int[]{edge, (aMid << 24) | rgb, 0x00000000}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        // bright edge line
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1f, fw * 0.0022f));
        p.setShader(new LinearGradient(cornerX, y0, ex, ey,
                new int[]{edge, ((aEdge * 60 / 100) << 24) | rgb, 0x00000000}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawLine(cornerX, y0, ex, ey, p);
        p.setShader(null);
    }

    private void drawSkyline(Canvas c, float fw) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        float barW = fw * (12f / 1200f), gap = fw * (10f / 1200f);
        float baseY = fw * (610f / 1200f);
        int base = blue ? (dark ? 0xCC3AD9FF : 0xD02F9BFF)
                        : (dark ? 0xCCFF7A1F : 0xD9FF8A2B);
        int n = 10;
        // left block
        for (int i = 0; i < n; i++) {
            float frac = 0.32f + 0.68f * (((i * 7 + 3) % 11) / 10f);
            if (i == 2 || i == 4) frac = 1f;
            float hB = fw * (185f / 1200f) * frac;
            float x = fw * (22f / 1200f) + i * (barW + gap);
            int a = (base >>> 24) * (i % 3 == 0 ? 100 : 78) / 100;
            p.setColor((base & 0x00FFFFFF) | (a << 24));
            r.set(x, baseY - hB, x + barW, baseY);
            c.drawRoundRect(r, barW / 2f, barW / 2f, p);
        }
        // right block
        for (int i = 0; i < n; i++) {
            float frac = 0.32f + 0.68f * (((i * 5 + 2) % 11) / 10f);
            if (i == 3 || i == 6) frac = 1f;
            float hB = fw * (185f / 1200f) * frac;
            float x = fw - fw * (22f / 1200f) - (i + 1) * barW - i * gap;
            int a = (base >>> 24) * (i % 3 == 0 ? 100 : 78) / 100;
            p.setColor((base & 0x00FFFFFF) | (a << 24));
            r.set(x, baseY - hB, x + barW, baseY);
            c.drawRoundRect(r, barW / 2f, barW / 2f, p);
        }
    }

    private void streak(Canvas c, float x1, float y1, float x2, float y2, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        int mid = blue ? (dark ? 0x993AD9FF : 0x443A9BFF)
                       : (dark ? 0x99FF8A2E : 0x44FF8A2E);
        p.setShader(new LinearGradient(x1, y1, x2, y2,
                new int[]{0x00000000, mid, 0x00000000}, null, Shader.TileMode.CLAMP));
        p.setStrokeWidth(width * 3.2f);
        p.setAlpha(60);
        c.drawLine(x1, y1, x2, y2, p);
        p.setAlpha(210);
        p.setStrokeWidth(width);
        c.drawLine(x1, y1, x2, y2, p);
        p.setAlpha(255);
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
