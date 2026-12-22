package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Crisp vector-style icons drawn in code (no emoji, no assets).
 *  1.45: one unified icon family — the same 0.16–0.84 optical grid, rounded corners
 *  (≈0.09u), round caps/joins and consistent geometry across every icon.
 *  Kinds: play pause next prev speaker eq note chevron clock headphones key pin sun moon
 *  home star heart heart_o cal gear link lock telegram globe facebook mic menu bell info
 *  broadcast cast car share star_o edit delete device email shield refresh logout check close
 *  user mango back */
public class IconView extends View {
    private String kind = "play";
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path p = new Path();
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public IconView(Context c, String k) {
        super(c);
        kind = k;
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xFF171A22);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(0xFF171A22);
    }

    public void setKind(String k) { kind = k; invalidate(); }
    public void setColorInt(int color) {
        fill.setColor(color);
        stroke.setColor(color);
        textPaint.setColor(color);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float u = Math.min(getWidth(), getHeight());
        if (u <= 0) return;
        float w = getWidth(), h = getHeight();
        c.save();
        c.translate((w - u) / 2f, (h - u) / 2f);
        stroke.setStrokeWidth(u * 0.09f);
        p.reset();
        switch (kind) {
            case "play":
                p.moveTo(u * .30f, u * .20f);
                p.lineTo(u * .30f, u * .80f);
                p.lineTo(u * .78f, u * .50f);
                p.close();
                c.drawPath(p, fill);
                break;
            case "pause":
                r.set(u * .26f, u * .22f, u * .43f, u * .78f);
                c.drawRoundRect(r, u * .04f, u * .04f, fill);
                r.set(u * .57f, u * .22f, u * .74f, u * .78f);
                c.drawRoundRect(r, u * .04f, u * .04f, fill);
                break;
            case "next":
                p.moveTo(u * .22f, u * .22f);
                p.lineTo(u * .22f, u * .78f);
                p.lineTo(u * .58f, u * .50f);
                p.close();
                c.drawPath(p, fill);
                r.set(u * .64f, u * .22f, u * .74f, u * .78f);
                c.drawRoundRect(r, u * .03f, u * .03f, fill);
                break;
            case "prev":
                p.moveTo(u * .78f, u * .22f);
                p.lineTo(u * .78f, u * .78f);
                p.lineTo(u * .42f, u * .50f);
                p.close();
                c.drawPath(p, fill);
                r.set(u * .26f, u * .22f, u * .36f, u * .78f);
                c.drawRoundRect(r, u * .03f, u * .03f, fill);
                break;
            case "speaker":
                p.moveTo(u * .16f, u * .40f);
                p.lineTo(u * .34f, u * .40f);
                p.lineTo(u * .52f, u * .22f);
                p.lineTo(u * .52f, u * .78f);
                p.lineTo(u * .34f, u * .60f);
                p.lineTo(u * .16f, u * .60f);
                p.close();
                c.drawPath(p, fill);
                r.set(u * .52f, u * .36f, u * .76f, u * .64f);
                c.drawArc(r, -55, 110, false, stroke);
                r.set(u * .52f, u * .24f, u * .90f, u * .76f);
                c.drawArc(r, -55, 110, false, stroke);
                break;
            case "eq": {
                float[] hs = {.34f, .62f, .48f, .78f, .42f};
                for (int i = 0; i < hs.length; i++) {
                    float cx = u * (.16f + i * .17f);
                    float bw = u * .10f;
                    float bh = u * hs[i];
                    r.set(cx - bw / 2, u - bh - u * .12f, cx + bw / 2, u - u * .12f);
                    c.drawRoundRect(r, bw / 2, bw / 2, fill);
                }
                break;
            }
            case "note":
                r.set(u * .20f, u * .62f, u * .40f, u * .82f);
                c.drawOval(r, fill);
                r.set(u * .58f, u * .56f, u * .78f, u * .76f);
                c.drawOval(r, fill);
                r.set(u * .34f, u * .26f, u * .40f, u * .70f);
                c.drawRect(r, fill);
                r.set(u * .72f, u * .20f, u * .78f, u * .64f);
                c.drawRect(r, fill);
                p.moveTo(u * .34f, u * .26f);
                p.lineTo(u * .78f, u * .20f);
                p.lineTo(u * .78f, u * .32f);
                p.lineTo(u * .34f, u * .38f);
                p.close();
                c.drawPath(p, fill);
                break;
            case "chevron":
                p.moveTo(u * .28f, u * .38f);
                p.lineTo(u * .50f, u * .62f);
                p.lineTo(u * .72f, u * .38f);
                c.drawPath(p, stroke);
                break;
            case "clock":
                c.drawCircle(u * .5f, u * .5f, u * .30f, stroke);
                c.drawLine(u * .5f, u * .5f, u * .5f, u * .32f, stroke);
                c.drawLine(u * .5f, u * .5f, u * .63f, u * .57f, stroke);
                break;
            case "headphones":
                stroke.setStrokeWidth(u * .09f);
                r.set(u * .18f, u * .16f, u * .82f, u * .80f);
                c.drawArc(r, 180, 180, false, stroke);
                r.set(u * .16f, u * .48f, u * .34f, u * .82f);
                c.drawRoundRect(r, u * .08f, u * .08f, fill);
                r.set(u * .66f, u * .48f, u * .84f, u * .82f);
                c.drawRoundRect(r, u * .08f, u * .08f, fill);
                break;
            case "key":
                stroke.setStrokeWidth(u * .10f);
                c.drawCircle(u * .32f, u * .50f, u * .15f, stroke);
                c.drawLine(u * .46f, u * .50f, u * .86f, u * .50f, stroke);
                c.drawLine(u * .70f, u * .50f, u * .70f, u * .66f, stroke);
                c.drawLine(u * .84f, u * .50f, u * .84f, u * .64f, stroke);
                break;
            case "pin":
                c.drawCircle(u * .5f, u * .36f, u * .17f, fill);
                p.moveTo(u * .345f, u * .42f);
                p.lineTo(u * .655f, u * .42f);
                p.lineTo(u * .5f, u * .82f);
                p.close();
                c.drawPath(p, fill);
                break;
            case "sun":
                c.drawCircle(u * .5f, u * .5f, u * .15f, fill);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    c.drawLine(u * .5f + (float) (u * .24f * Math.cos(a)), u * .5f + (float) (u * .24f * Math.sin(a)),
                            u * .5f + (float) (u * .34f * Math.cos(a)), u * .5f + (float) (u * .34f * Math.sin(a)), stroke);
                }
                break;
            case "moon": {
                Path big = new Path();
                big.addCircle(u * .46f, u * .52f, u * .30f, Path.Direction.CW);
                Path cut = new Path();
                cut.addCircle(u * .62f, u * .40f, u * .26f, Path.Direction.CW);
                big.op(cut, Path.Op.DIFFERENCE);
                c.drawPath(big, fill);
                break;
            }
            case "home":
                p.moveTo(u * .18f, u * .50f);
                p.lineTo(u * .50f, u * .20f);
                p.lineTo(u * .82f, u * .50f);
                c.drawPath(p, stroke);
                r.set(u * .28f, u * .48f, u * .72f, u * .80f);
                p.reset();
                p.moveTo(u * .28f, u * .48f);
                p.lineTo(u * .28f, u * .80f);
                p.lineTo(u * .72f, u * .80f);
                p.lineTo(u * .72f, u * .48f);
                c.drawPath(p, stroke);
                break;
            case "star": {
                p.reset();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float rad = (i % 2 == 0) ? u * .32f : u * .14f;
                    float x = u * .5f + (float) (rad * Math.cos(a));
                    float y = u * .52f + (float) (rad * Math.sin(a));
                    if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                }
                p.close();
                c.drawPath(p, fill);
                break;
            }
            case "heart": {
                p.moveTo(u * .50f, u * .82f);
                p.cubicTo(u * .14f, u * .58f, u * .12f, u * .30f, u * .32f, u * .22f);
                p.cubicTo(u * .42f, u * .18f, u * .48f, u * .25f, u * .50f, u * .32f);
                p.cubicTo(u * .52f, u * .25f, u * .58f, u * .18f, u * .68f, u * .22f);
                p.cubicTo(u * .88f, u * .30f, u * .86f, u * .58f, u * .50f, u * .82f);
                p.close();
                c.drawPath(p, fill);
                break;
            }
            case "heart_o": {
                p.moveTo(u * .50f, u * .78f);
                p.cubicTo(u * .18f, u * .56f, u * .16f, u * .32f, u * .34f, u * .25f);
                p.cubicTo(u * .43f, u * .21f, u * .48f, u * .27f, u * .50f, u * .34f);
                p.cubicTo(u * .52f, u * .27f, u * .57f, u * .21f, u * .66f, u * .25f);
                p.cubicTo(u * .84f, u * .32f, u * .82f, u * .56f, u * .50f, u * .78f);
                p.close();
                c.drawPath(p, stroke);
                break;
            }
            case "cal":
                r.set(u * .20f, u * .26f, u * .80f, u * .80f);
                c.drawRoundRect(r, u * .09f, u * .09f, stroke);
                c.drawLine(u * .20f, u * .44f, u * .80f, u * .44f, stroke);
                c.drawLine(u * .35f, u * .16f, u * .35f, u * .32f, stroke);
                c.drawLine(u * .65f, u * .16f, u * .65f, u * .32f, stroke);
                break;
            case "gear": {
                // proper cog: inner ring + 8 rounded teeth + hub, same family as the outline icons
                c.drawCircle(u * .5f, u * .5f, u * .23f, stroke);
                float tooth = u * .085f;
                stroke.setStrokeWidth(tooth);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    c.drawLine(u * .5f + (float) (u * .24f * Math.cos(a)), u * .5f + (float) (u * .24f * Math.sin(a)),
                            u * .5f + (float) (u * .34f * Math.cos(a)), u * .5f + (float) (u * .34f * Math.sin(a)), stroke);
                }
                stroke.setStrokeWidth(u * .085f);
                c.drawCircle(u * .5f, u * .5f, u * .065f, stroke);
                break;
            }
            case "file":
                // 1.5.36: a document with a folded corner and three text lines, same stroke family.
                r.set(u * .24f, u * .12f, u * .76f, u * .88f);
                c.drawRoundRect(r, u * .07f, u * .07f, stroke);
                c.drawLine(u * .56f, u * .12f, u * .76f, u * .32f, stroke);
                c.drawLine(u * .56f, u * .12f, u * .56f, u * .32f, stroke);
                c.drawLine(u * .56f, u * .32f, u * .76f, u * .32f, stroke);
                c.drawLine(u * .34f, u * .46f, u * .66f, u * .46f, stroke);
                c.drawLine(u * .34f, u * .60f, u * .66f, u * .60f, stroke);
                c.drawLine(u * .34f, u * .74f, u * .58f, u * .74f, stroke);
                break;
            case "link":
                // classic diagonal chain, two rounded links in the shared family grid
                c.save();
                c.rotate(-45f, u * .5f, u * .5f);
                r.set(u * .13f, u * .36f, u * .56f, u * .64f);
                c.drawRoundRect(r, u * .14f, u * .14f, stroke);
                r.set(u * .44f, u * .36f, u * .87f, u * .64f);
                c.drawRoundRect(r, u * .14f, u * .14f, stroke);
                c.restore();
                break;
            case "lock":
                r.set(u * .24f, u * .44f, u * .76f, u * .84f);
                c.drawRoundRect(r, u * .09f, u * .09f, stroke);
                r.set(u * .33f, u * .18f, u * .67f, u * .60f);
                c.drawArc(r, 180, 180, false, stroke);
                c.drawCircle(u * .50f, u * .61f, u * .045f, fill);
                c.drawLine(u * .50f, u * .64f, u * .50f, u * .72f, stroke);
                break;
            case "telegram":
                // paper plane, drawn inside the shared 0.16-0.84 grid
                p.moveTo(u * .84f, u * .17f);
                p.lineTo(u * .15f, u * .51f);
                p.lineTo(u * .41f, u * .59f);
                p.lineTo(u * .48f, u * .83f);
                p.lineTo(u * .60f, u * .65f);
                p.lineTo(u * .72f, u * .55f);
                p.close();
                c.drawPath(p, fill);
                break;
            case "globe":
                // web / portal: same outline family as clock & info
                c.drawCircle(u * .5f, u * .5f, u * .33f, stroke);
                r.set(u * .34f, u * .17f, u * .66f, u * .83f);
                c.drawOval(r, stroke);
                c.drawLine(u * .17f, u * .50f, u * .83f, u * .50f, stroke);
                break;
            case "facebook": {
                // rounded badge + vector "f" stroke, same family as telegram/globe
                r.set(u * .17f, u * .17f, u * .83f, u * .83f);
                c.drawRoundRect(r, u * .18f, u * .18f, stroke);
                stroke.setStrokeWidth(u * .095f);
                p.reset();
                p.moveTo(u * .60f, u * .30f);
                p.lineTo(u * .49f, u * .30f);
                p.cubicTo(u * .43f, u * .30f, u * .42f, u * .35f, u * .42f, u * .41f);
                p.lineTo(u * .42f, u * .46f);
                p.moveTo(u * .33f, u * .52f);
                p.lineTo(u * .58f, u * .52f);
                p.moveTo(u * .47f, u * .46f);
                p.lineTo(u * .47f, u * .72f);
                p.moveTo(u * .36f, u * .72f);
                p.lineTo(u * .58f, u * .72f);
                c.drawPath(p, stroke);
                break;
            }
            case "mic":
                r.set(u * .38f, u * .14f, u * .62f, u * .54f);
                c.drawRoundRect(r, u * .12f, u * .12f, stroke);
                r.set(u * .28f, u * .36f, u * .72f, u * .68f);
                c.drawArc(r, 0, 180, false, stroke);
                c.drawLine(u * .5f, u * .68f, u * .5f, u * .82f, stroke);
                c.drawLine(u * .38f, u * .82f, u * .62f, u * .82f, stroke);
                break;
            case "menu":
                stroke.setStrokeWidth(u * .11f);
                c.drawLine(u * .20f, u * .28f, u * .80f, u * .28f, stroke);
                c.drawLine(u * .20f, u * .50f, u * .80f, u * .50f, stroke);
                c.drawLine(u * .20f, u * .72f, u * .80f, u * .72f, stroke);
                break;
            case "bell":
                p.reset();
                p.moveTo(u * .20f, u * .68f);
                p.cubicTo(u * .31f, u * .60f, u * .29f, u * .50f, u * .30f, u * .41f);
                p.cubicTo(u * .31f, u * .24f, u * .41f, u * .15f, u * .50f, u * .15f);
                p.cubicTo(u * .59f, u * .15f, u * .69f, u * .24f, u * .70f, u * .41f);
                p.cubicTo(u * .71f, u * .50f, u * .69f, u * .60f, u * .80f, u * .68f);
                p.close();
                c.drawPath(p, fill);
                c.drawCircle(u * .50f, u * .79f, u * .09f, fill);
                break;
            case "info":
                c.drawCircle(u * .50f, u * .50f, u * .33f, stroke);
                c.drawCircle(u * .50f, u * .33f, u * .052f, fill);
                stroke.setStrokeWidth(u * .10f);
                c.drawLine(u * .50f, u * .44f, u * .50f, u * .69f, stroke);
                break;
            case "tower": {
                // 1.5.53: broadcast tower with signal arcs, as on the reference card.
                stroke.setStrokeWidth(u * .055f);
                p.reset();
                p.moveTo(u * .50f, u * .22f);
                p.lineTo(u * .30f, u * .82f);
                p.lineTo(u * .70f, u * .82f);
                p.close();
                c.drawPath(p, stroke);
                c.drawLine(u * .41f, u * .52f, u * .61f, u * .72f, stroke);
                c.drawLine(u * .59f, u * .52f, u * .39f, u * .72f, stroke);
                c.drawLine(u * .36f, u * .66f, u * .64f, u * .66f, stroke);
                c.drawCircle(u * .50f, u * .19f, u * .055f, fill);
                for (float rr : new float[]{u * .15f, u * .27f}) {
                    r.set(u * .50f - rr, u * .19f - rr, u * .50f + rr, u * .19f + rr);
                    c.drawArc(r, 125, 110, false, stroke);
                    c.drawArc(r, -55, 110, false, stroke);
                }
                break;
            }
            case "broadcast": {
                c.drawCircle(u * .50f, u * .66f, u * .075f, fill);
                stroke.setStrokeWidth(u * .075f);
                float[] radii = {u * .18f, u * .31f};
                for (float rr : radii) {
                    r.set(u * .50f - rr, u * .62f - rr, u * .50f + rr, u * .62f + rr);
                    c.drawArc(r, 205, 130, false, stroke);
                }
                c.drawLine(u * .50f, u * .64f, u * .50f, u * .84f, stroke);
                break;
            }
            case "cast":
                stroke.setStrokeWidth(u * .085f);
                p.reset();
                p.moveTo(u * .22f, u * .30f);
                p.lineTo(u * .78f, u * .30f);
                p.lineTo(u * .78f, u * .68f);
                p.lineTo(u * .50f, u * .68f);
                c.drawPath(p, stroke);
                c.drawCircle(u * .22f, u * .72f, u * .045f, fill);
                for (float rr : new float[]{u * .14f, u * .25f}) {
                    r.set(u * .22f - rr, u * .72f - rr, u * .22f + rr, u * .72f + rr);
                    c.drawArc(r, -90, 90, false, stroke);
                }
                break;
            case "car":
                stroke.setStrokeWidth(u * .075f);
                p.reset();
                p.moveTo(u * .17f, u * .64f);
                p.lineTo(u * .23f, u * .46f);
                p.lineTo(u * .32f, u * .36f);
                p.lineTo(u * .68f, u * .36f);
                p.lineTo(u * .77f, u * .46f);
                p.lineTo(u * .83f, u * .64f);
                p.lineTo(u * .83f, u * .74f);
                p.lineTo(u * .17f, u * .74f);
                p.close();
                c.drawPath(p, stroke);
                c.drawCircle(u * .30f, u * .76f, u * .065f, fill);
                c.drawCircle(u * .70f, u * .76f, u * .065f, fill);
                c.drawLine(u * .30f, u * .50f, u * .70f, u * .50f, stroke);
                break;
            case "share":
                stroke.setStrokeWidth(u * .075f);
                c.drawLine(u * .66f, u * .27f, u * .34f, u * .46f, stroke);
                c.drawLine(u * .34f, u * .54f, u * .66f, u * .73f, stroke);
                c.drawCircle(u * .70f, u * .24f, u * .085f, fill);
                c.drawCircle(u * .30f, u * .50f, u * .085f, fill);
                c.drawCircle(u * .70f, u * .76f, u * .085f, fill);
                break;
            case "star_o": {
                p.reset();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float rad = (i % 2 == 0) ? u * .32f : u * .14f;
                    float x = u * .5f + (float) (rad * Math.cos(a));
                    float y = u * .52f + (float) (rad * Math.sin(a));
                    if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                }
                p.close();
                c.drawPath(p, stroke);
                break;
            }
            case "edit":
                stroke.setStrokeWidth(u * .08f);
                p.reset();
                p.moveTo(u * .22f, u * .78f);
                p.lineTo(u * .26f, u * .62f);
                p.lineTo(u * .64f, u * .24f);
                p.lineTo(u * .76f, u * .36f);
                p.lineTo(u * .38f, u * .74f);
                p.close();
                c.drawPath(p, stroke);
                c.drawLine(u * .58f, u * .30f, u * .70f, u * .42f, stroke);
                break;
            case "delete":
                stroke.setStrokeWidth(u * .08f);
                c.drawLine(u * .22f, u * .30f, u * .78f, u * .30f, stroke);
                c.drawLine(u * .40f, u * .22f, u * .60f, u * .22f, stroke);
                r.set(u * .30f, u * .34f, u * .70f, u * .82f);
                c.drawRoundRect(r, u * .05f, u * .05f, stroke);
                c.drawLine(u * .43f, u * .44f, u * .43f, u * .72f, stroke);
                c.drawLine(u * .57f, u * .44f, u * .57f, u * .72f, stroke);
                break;
            case "device":
                stroke.setStrokeWidth(u * .08f);
                r.set(u * .18f, u * .28f, u * .82f, u * .72f);
                c.drawRoundRect(r, u * .08f, u * .08f, stroke);
                c.drawCircle(u * .50f, u * .50f, u * .08f, stroke);
                c.drawLine(u * .46f, u * .78f, u * .54f, u * .78f, stroke);
                break;
            case "email":
                stroke.setStrokeWidth(u * .08f);
                r.set(u * .16f, u * .26f, u * .84f, u * .74f);
                c.drawRoundRect(r, u * .09f, u * .09f, stroke);
                c.drawLine(u * .20f, u * .32f, u * .50f, u * .55f, stroke);
                c.drawLine(u * .80f, u * .32f, u * .50f, u * .55f, stroke);
                break;
            case "shield":
                stroke.setStrokeWidth(u * .08f);
                p.reset();
                p.moveTo(u * .50f, u * .16f);
                p.lineTo(u * .80f, u * .28f);
                p.lineTo(u * .78f, u * .58f);
                p.lineTo(u * .50f, u * .84f);
                p.lineTo(u * .22f, u * .58f);
                p.lineTo(u * .20f, u * .28f);
                p.close();
                c.drawPath(p, stroke);
                c.drawLine(u * .37f, u * .50f, u * .46f, u * .60f, stroke);
                c.drawLine(u * .46f, u * .60f, u * .64f, u * .40f, stroke);
                break;
            case "refresh":
                stroke.setStrokeWidth(u * .09f);
                r.set(u * .22f, u * .22f, u * .78f, u * .78f);
                c.drawArc(r, -50, 290, false, stroke);
                p.reset();
                p.moveTo(u * .78f, u * .28f);
                p.lineTo(u * .78f, u * .46f);
                p.lineTo(u * .60f, u * .42f);
                c.drawPath(p, stroke);
                break;
            case "logout":
                stroke.setStrokeWidth(u * .08f);
                p.reset();
                p.moveTo(u * .46f, u * .20f);
                p.lineTo(u * .24f, u * .20f);
                p.lineTo(u * .24f, u * .80f);
                p.lineTo(u * .46f, u * .80f);
                c.drawPath(p, stroke);
                c.drawLine(u * .48f, u * .50f, u * .82f, u * .50f, stroke);
                c.drawLine(u * .68f, u * .36f, u * .82f, u * .50f, stroke);
                c.drawLine(u * .68f, u * .64f, u * .82f, u * .50f, stroke);
                break;
            case "check":
                stroke.setStrokeWidth(u * .11f);
                p.reset();
                p.moveTo(u * .24f, u * .52f);
                p.lineTo(u * .43f, u * .70f);
                p.lineTo(u * .78f, u * .30f);
                c.drawPath(p, stroke);
                break;
            case "close":
                stroke.setStrokeWidth(u * .10f);
                c.drawLine(u * .26f, u * .26f, u * .74f, u * .74f, stroke);
                c.drawLine(u * .74f, u * .26f, u * .26f, u * .74f, stroke);
                break;
            case "user":
                stroke.setStrokeWidth(u * .08f);
                c.drawCircle(u * .50f, u * .34f, u * .14f, stroke);
                r.set(u * .24f, u * .54f, u * .76f, u * .90f);
                c.drawArc(r, 180, 180, false, stroke);
                break;
            case "mango": {
                // simple rounded mango mark
                fill.setColor(fill.getColor());
                r.set(u * .18f, u * .24f, u * .82f, u * .80f);
                c.drawRoundRect(r, u * .30f, u * .30f, fill);
                stroke.setStrokeWidth(u * .06f);
                break;
            }
            case "back":
                stroke.setStrokeWidth(u * .10f);
                p.reset();
                p.moveTo(u * .62f, u * .26f);
                p.lineTo(u * .36f, u * .50f);
                p.lineTo(u * .62f, u * .74f);
                c.drawPath(p, stroke);
                break;
            case "radio":
                // 1.5.05: classic radio receiver (body, dial, speaker, antenna) in the same
                // line-icon family as the other tab icons.
                stroke.setStrokeWidth(u * .075f);
                r.set(u * .14f, u * .38f, u * .86f, u * .82f);
                c.drawRoundRect(r, u * .09f, u * .09f, stroke);
                c.drawLine(u * .30f, u * .38f, u * .62f, u * .18f, stroke);
                c.drawCircle(u * .68f, u * .60f, u * .11f, stroke);
                c.drawCircle(u * .68f, u * .60f, u * .035f, fill);
                c.drawLine(u * .25f, u * .52f, u * .45f, u * .52f, stroke);
                c.drawLine(u * .25f, u * .64f, u * .45f, u * .64f, stroke);
                break;
            case "download":
                // 1.5.05: download arrow over a tray
                stroke.setStrokeWidth(u * .10f);
                c.drawLine(u * .50f, u * .16f, u * .50f, u * .62f, stroke);
                p.reset();
                p.moveTo(u * .32f, u * .46f);
                p.lineTo(u * .50f, u * .64f);
                p.lineTo(u * .68f, u * .46f);
                c.drawPath(p, stroke);
                c.drawLine(u * .20f, u * .82f, u * .80f, u * .82f, stroke);
                break;
        }
        c.restore();
    }
}
