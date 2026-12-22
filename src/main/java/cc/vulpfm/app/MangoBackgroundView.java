package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** 1.42: MetaMango tab backdrop exactly in the spirit of FoxFM 1.6.1:
 *  deep navy #0A0F1C, faint grid lines, and a few soft glows. Drawn in code. */
final class MangoBackgroundView extends View {
    private static final int BG = 0xFF0A0F1C;
    private static final int GRID = 0xFF1A223A;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int cell;

    MangoBackgroundView(Context c) {
        super(c);
        fill.setStyle(Paint.Style.STROKE);
        grid.setStyle(Paint.Style.STROKE);
        grid.setColor(GRID);
        float d = Ui.density(c);
        grid.setStrokeWidth(Math.max(1f, d * 0.7f));
        cell = Math.max(1, (int) (28 * d));
    }

    private void drawGlow(Canvas c, float cx, float cy, float r, int color) {
        glow.setShader(new RadialGradient(cx, cy, r, new int[]{color, 0x00000000}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, glow);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        c.drawColor(BG);
        // soft navy/orange glows like the reference Mango dashboard
        drawGlow(c, w * 0.18f, h * 0.12f, Math.max(w, h) * 0.55f, 0x553B82F6);
        drawGlow(c, w * 0.90f, h * 0.22f, Math.max(w, h) * 0.42f, 0x33FF7A00);
        drawGlow(c, w * 0.50f, h * 0.78f, Math.max(w, h) * 0.55f, 0x2238BDF8);
        // faint grid
        for (int x = 0; x <= w + cell; x += cell) c.drawLine(x, 0, x, h, grid);
        for (int y = 0; y <= h + cell; y += cell) c.drawLine(0, y, w, y, grid);
    }
}
