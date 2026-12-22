package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Diagonal corner stripes behind the home content, echoing the reference artwork. */
public class BgView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean dark;

    public BgView(Context c) { super(c); }
    public void setDark(boolean d) { dark = d; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int orange = dark ? 0xFFB3550F : 0xFFFF6A00;
        int darkBand = dark ? 0xFF060606 : 0xFF23262E;
        int lightBand = dark ? 0xFF1A130E : 0xFFE9EBF0;
        float d = (float) Math.min(w, h) * 0.011f;

        // top-left corner
        c.save();
        c.rotate(-38, 0, 0);
        drawBands(c, -h, w, d, orange, darkBand, lightBand);
        c.restore();

        // bottom-right corner
        c.save();
        c.rotate(-38, w, h);
        drawBands(c, w - w * 0.55f, w + h, d, orange, darkBand, lightBand);
        c.restore();
    }

    private void drawBands(Canvas c, float x0, float x1, float d, int orange, int darkBand, int lightBand) {
        float y = -d * 26f;
        p.setColor(orange);
        c.drawRect(x0, y, x1, y + d * 10, p);
        p.setColor(lightBand);
        c.drawRect(x0, y + d * 10, x1, y + d * 13, p);
        p.setColor(darkBand);
        c.drawRect(x0, y + d * 13, x1, y + d * 19, p);
        p.setColor(orange);
        c.drawRect(x0, y + d * 19, x1, y + d * 22, p);
    }
}
