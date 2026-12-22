package cc.vulpfm.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.Base64;

import androidx.core.graphics.PathParser;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SVG -> Bitmap renderer for live-feed.net channel logos (no external libraries).
 *
 * 1.36 decoded simple SVGs (path/rect/circle/ellipse/line/polygon, class styles, transforms),
 * which fixed most channel logos. 1.37 makes it handle the rest of the real channel files:
 *  - SVGs that start with a comment / DOCTYPE (and any DOCTYPE is stripped safely instead of
 *    making XML parsing fail),
 *  - gradients (linearGradient / radialGradient with stops and href inheritance),
 *  - &lt;use href="#id"&gt; references and embedded base64 &lt;image&gt;,
 *  - CSS selectors by tag / #id / .class (not just .class),
 *  - the full set of common CSS colour names and fill-opacity / stroke-opacity,
 *  - correct opacity multiplication down the group tree.
 * Anything it cannot draw returns null so the caller keeps the clear letter fallback.
 *
 * 1.38: fixes transform order. Element transforms (e.g. the translate(-200.1,-200.45) group in
 * Thmanyah.svg) were concatenated in pixel space AFTER the viewBox scale/centering, which pushed
 * the whole drawing outside the bitmap and left a transparent image (and hid the letter fallback).
 * Now local transforms are applied in user units before the viewBox mapping, and nested group
 * transforms compose in the SVG order.
 */
final class SvgDecoder {

    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)\\}");
    private static final Pattern FN = Pattern.compile("([a-zA-Z]+)\\s*\\(([^)]*)\\)");
    private static final Pattern SIMPLE_SEL = Pattern.compile("^([A-Za-z][A-Za-z0-9_-]*)?((?:[.#][A-Za-z0-9_-]+)*)$");

    private static final Map<String, Integer> NAMED = new HashMap<>();
    static {
        NAMED.put("black", 0xFF000000); NAMED.put("white", 0xFFFFFFFF);
        NAMED.put("red", 0xFFFF0000); NAMED.put("green", 0xFF008000);
        NAMED.put("lime", 0xFF00FF00); NAMED.put("blue", 0xFF0000FF);
        NAMED.put("yellow", 0xFFFFFF00); NAMED.put("cyan", 0xFF00FFFF);
        NAMED.put("aqua", 0xFF00FFFF); NAMED.put("magenta", 0xFFFF00FF);
        NAMED.put("fuchsia", 0xFFFF00FF); NAMED.put("orange", 0xFFFFA500);
        NAMED.put("purple", 0xFF800080); NAMED.put("gray", 0xFF808080);
        NAMED.put("grey", 0xFF808080); NAMED.put("silver", 0xFFC0C0C0);
        NAMED.put("maroon", 0xFF800000); NAMED.put("navy", 0xFF000080);
        NAMED.put("olive", 0xFF808000); NAMED.put("teal", 0xFF008080);
        NAMED.put("gold", 0xFFFFD700); NAMED.put("pink", 0xFFFFC0CB);
        NAMED.put("hotpink", 0xFFFF69B4); NAMED.put("deeppink", 0xFFFF1493);
        NAMED.put("crimson", 0xFFDC143C); NAMED.put("firebrick", 0xFFB22222);
        NAMED.put("darkred", 0xFF8B0000); NAMED.put("tomato", 0xFFFF6347);
        NAMED.put("orangered", 0xFFFF4500); NAMED.put("coral", 0xFFFF7F50);
        NAMED.put("salmon", 0xFFFA8072); NAMED.put("darkorange", 0xFFFF8C00);
        NAMED.put("brown", 0xFFA52A2A); NAMED.put("sienna", 0xFFA0522D);
        NAMED.put("chocolate", 0xFFD2691E); NAMED.put("khaki", 0xFFF0E68C);
        NAMED.put("beige", 0xFFF5F5DC); NAMED.put("ivory", 0xFFFFFFF0);
        NAMED.put("darkblue", 0xFF00008B); NAMED.put("mediumblue", 0xFF0000CD);
        NAMED.put("royalblue", 0xFF4169E1); NAMED.put("steelblue", 0xFF4682B4);
        NAMED.put("dodgerblue", 0xFF1E90FF); NAMED.put("deepskyblue", 0xFF00BFFF);
        NAMED.put("skyblue", 0xFF87CEEB); NAMED.put("lightblue", 0xFFADD8E6);
        NAMED.put("darkgreen", 0xFF006400); NAMED.put("forestgreen", 0xFF228B22);
        NAMED.put("seagreen", 0xFF2E8B57); NAMED.put("limegreen", 0xFF32CD32);
        NAMED.put("darkgray", 0xFFA9A9A9); NAMED.put("darkgrey", 0xFFA9A9A9);
        NAMED.put("lightgray", 0xFFD3D3D3); NAMED.put("lightgrey", 0xFFD3D3D3);
        NAMED.put("dimgray", 0xFF696969); NAMED.put("dimgrey", 0xFF696969);
        NAMED.put("whitesmoke", 0xFFF5F5F5); NAMED.put("gainsboro", 0xFFDCDCDC);
        NAMED.put("indigo", 0xFF4B0082); NAMED.put("violet", 0xFFEE82EE);
        NAMED.put("plum", 0xFFDDA0DD); NAMED.put("orchid", 0xFFDA70D6);
        NAMED.put("lavender", 0xFFE6E6FA); NAMED.put("turquoise", 0xFF40E0D0);
        NAMED.put("darkturquoise", 0xFF00CED1); NAMED.put("midnightblue", 0xFF191970);
        NAMED.put("slategray", 0xFF708090); NAMED.put("lightgray", 0xFFD3D3D3);
    }

    private SvgDecoder() {}

    static boolean looksLikeSvg(byte[] data) {
        if (data == null || data.length < 8) return false;
        int n = Math.min(data.length, 4096);
        String head = new String(data, 0, n, StandardCharsets.UTF_8);
        if (head.startsWith("\uFEFF")) head = head.substring(1);
        head = head.trim();
        if (!head.startsWith("<")) return false;
        String low = head.toLowerCase(Locale.US);
        if (!low.contains("<svg")) return false;
        // XML prolog, comments, or a DOCTYPE may come before <svg>.
        return low.startsWith("<svg") || low.startsWith("<?xml") || low.startsWith("<!--")
                || low.startsWith("<!doctype");
    }

    /** Renders the SVG into a square targetPx bitmap (transparent background), or null. */
    static Bitmap render(byte[] data, int targetPx) {
        if (data == null || data.length == 0) return null;
        if (targetPx < 16) targetPx = 16;
        if (targetPx > 1024) targetPx = 1024;
        try {
            Document doc = parseDocument(data);
            Element root = doc.getDocumentElement();
            if (root == null) return null;
            String tag = local(root.getTagName());
            if (!"svg".equals(tag)) return null;

            float[] vb = viewBox(root);
            float vbX = vb[0], vbY = vb[1], vbW = vb[2], vbH = vb[3];
            if (vbW <= 0 || vbH <= 0) return null;

            List<CssRule> css = parseCss(root);
            Map<String, Element> ids = collectIds(root);
            Map<String, GradientDef> gradients = parseGradients(root);

            Bitmap bmp = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            float scale = Math.min(targetPx / vbW, targetPx / vbH);
            Matrix base = new Matrix();
            base.postScale(scale, scale);
            base.postTranslate((targetPx - vbW * scale) / 2f - vbX * scale,
                    (targetPx - vbH * scale) / 2f - vbY * scale);

            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setStyle(Paint.Style.FILL);
            Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);

            Style inherited = new Style();
            inherited.fill = Color.BLACK;
            inherited.fillPresent = true;
            int[] drawn = new int[]{0};
            drawNode(root, canvas, fill, stroke, css, ids, gradients, inherited, base,
                    new Matrix(), drawn, 0);
            if (drawn[0] == 0) {
                bmp.recycle();
                return null;
            }
            return bmp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Document parseDocument(byte[] data) throws Exception {
        Exception first = null;
        try {
            return newBuilder().parse(new ByteArrayInputStream(data));
        } catch (Exception e) {
            first = e;
        }
        // Many Illustrator exports carry a DOCTYPE, which is rejected above for safety. Strip it
        // (and any XML encoding declaration mismatch) and try once more as UTF-8 text.
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            String clean = stripDoctype(text);
            if (clean != text) {
                return newBuilder().parse(new InputSource(new StringReader(clean)));
            }
        } catch (Exception ignored) { }
        throw first != null ? first : new Exception("xml");
    }

    private static javax.xml.parsers.DocumentBuilder newBuilder() throws Exception {
        javax.xml.parsers.DocumentBuilderFactory f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(false);
        try { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); } catch (Throwable ignored) { }
        try { f.setFeature("http://xml.org/sax/features/external-general-entities", false); } catch (Throwable ignored) { }
        try { f.setFeature("http://xml.org/sax/features/external-parameter-entities", false); } catch (Throwable ignored) { }
        try { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false); } catch (Throwable ignored) { }
        try { f.setExpandEntityReferences(false); } catch (Throwable ignored) { }
        return f.newDocumentBuilder();
    }

    private static String stripDoctype(String s) {
        int i = s.indexOf("<!DOCTYPE");
        if (i < 0) i = s.indexOf("<!doctype");
        if (i < 0) return s;
        int depth = 0;
        int j = i;
        for (; j < s.length(); j++) {
            char ch = s.charAt(j);
            if (ch == '[') depth++;
            else if (ch == ']' && depth > 0) depth--;
            else if (ch == '>' && depth == 0) { j++; break; }
        }
        return s.substring(0, i) + s.substring(Math.min(j, s.length()));
    }

    private static String local(String name) {
        if (name == null) return "";
        int i = name.indexOf(':');
        return (i >= 0 ? name.substring(i + 1) : name).toLowerCase(Locale.US);
    }

    private static float[] viewBox(Element root) {
        String vb = attr(root, "viewBox");
        if (vb == null || vb.trim().isEmpty()) vb = attr(root, "viewbox");
        if (vb != null && !vb.trim().isEmpty()) {
            String[] p = vb.trim().split("[\\s,]+");
            if (p.length == 4) {
                try {
                    return new float[]{Float.parseFloat(p[0]), Float.parseFloat(p[1]),
                            Float.parseFloat(p[2]), Float.parseFloat(p[3])};
                } catch (Exception ignored) { }
            }
        }
        float w = len(attr(root, "width"), 100f);
        float h = len(attr(root, "height"), 100f);
        if (w <= 0 || h <= 0) return new float[]{0, 0, 100, 100};
        return new float[]{0, 0, w, h};
    }

    private static float len(String v, float fallback) {
        if (v == null) return fallback;
        String s = v.trim().toLowerCase(Locale.US);
        if (s.endsWith("px")) s = s.substring(0, s.length() - 2);
        if (s.endsWith("%")) {
            Matcher m = Pattern.compile("[-+]?[0-9]*\\.?[0-9]+").matcher(s);
            if (!m.find()) return fallback;
            try { return Float.parseFloat(m.group()); } catch (Exception e) { return fallback; }
        }
        Matcher m = Pattern.compile("[-+]?[0-9]*\\.?[0-9]+(?:[eE][-+]?[0-9]+)?").matcher(s);
        if (!m.find()) return fallback;
        try { return Float.parseFloat(m.group()); } catch (Exception e) { return fallback; }
    }

    private static float fraction(String v, float fallback) {
        if (v == null || v.trim().isEmpty()) return fallback;
        String s = v.trim().toLowerCase(Locale.US);
        if (s.endsWith("%")) {
            float n = len(s, fallback * 100f);
            return n / 100f;
        }
        return len(s, fallback);
    }

    // ---------------------------------------------------------------- CSS

    private static final class CssRule {
        String tag;
        String id;
        List<String> classes = new ArrayList<>();
        Map<String, String> decl = new HashMap<>();

        boolean matches(Element el, String elTag) {
            if (tag != null && !tag.equals(elTag)) return false;
            if (id != null && !id.equals(attr(el, "id").trim())) return false;
            if (!classes.isEmpty()) {
                String c = attr(el, "class");
                if (c == null || c.isEmpty()) return false;
                List<String> have = new ArrayList<>();
                for (String p : c.trim().split("\\s+")) if (!p.isEmpty()) have.add(p);
                for (String want : classes) if (!have.contains(want)) return false;
            }
            return true;
        }
    }

    private static List<CssRule> parseCss(Element root) {
        List<CssRule> out = new ArrayList<>();
        NodeList styles = root.getElementsByTagName("style");
        for (int i = 0; i < styles.getLength(); i++) {
            String css = styles.item(i).getTextContent();
            if (css == null) continue;
            css = css.replace("/*", " ").replace("*/", " ");
            Matcher m = RULE.matcher(css);
            while (m.find()) {
                String sels = m.group(1);
                Map<String, String> decl = parseDecl(m.group(2));
                for (String part : sels.split(",")) {
                    CssRule r = parseSelector(part.trim());
                    if (r == null) continue;
                    r.decl = decl;
                    out.add(r);
                }
            }
        }
        return out;
    }

    private static CssRule parseSelector(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.isEmpty()) return null;
        if (s.indexOf(' ') >= 0 || s.indexOf('>') >= 0 || s.indexOf('+') >= 0
                || s.indexOf('~') >= 0 || s.indexOf(':') >= 0 || s.indexOf('[') >= 0
                || s.indexOf('*') >= 0) return null;
        Matcher m = SIMPLE_SEL.matcher(s);
        if (!m.matches()) return null;
        CssRule r = new CssRule();
        String tg = m.group(1);
        if (tg != null && !tg.isEmpty()) r.tag = tg.toLowerCase(Locale.US);
        String rest = m.group(2);
        if (rest != null) {
            int i = 0;
            while (i < rest.length()) {
                char kind = rest.charAt(i);
                int j = i + 1;
                while (j < rest.length() && rest.charAt(j) != '.' && rest.charAt(j) != '#') j++;
                String name = rest.substring(i + 1, j);
                if (kind == '#') r.id = name;
                else if (!name.isEmpty()) r.classes.add(name);
                i = j;
            }
        }
        return (r.tag != null || r.id != null || !r.classes.isEmpty()) ? r : null;
    }

    private static Map<String, String> parseDecl(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null) return map;
        for (String part : body.split(";")) {
            int c = part.indexOf(':');
            if (c <= 0) continue;
            String k = part.substring(0, c).trim().toLowerCase(Locale.US);
            String v = part.substring(c + 1).trim();
            int imp = v.toLowerCase(Locale.US).indexOf("!important");
            if (imp >= 0) v = v.substring(0, imp).trim();
            if (!k.isEmpty() && !v.isEmpty()) map.put(k, v);
        }
        return map;
    }

    // ---------------------------------------------------------------- gradients & ids

    private static final class Stop {
        float pos;
        int color;
    }

    private static final class GradientDef {
        boolean radial;
        boolean userSpace;
        float x1 = 0f, y1 = 0f, x2 = 1f, y2 = 0f;
        float cx = 0.5f, cy = 0.5f, r = 0.5f;
        List<Stop> stops = new ArrayList<>();
    }

    private static Map<String, Element> collectIds(Element root) {
        Map<String, Element> out = new HashMap<>();
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element el = (Element) all.item(i);
            String id = attr(el, "id").trim();
            if (!id.isEmpty()) out.put(id, el);
        }
        String rid = attr(root, "id").trim();
        if (!rid.isEmpty()) out.put(rid, root);
        return out;
    }

    private static Map<String, GradientDef> parseGradients(Element root) {
        Map<String, GradientDef> out = new HashMap<>();
        Map<String, Element> byId = new LinkedHashMap<>();
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element el = (Element) all.item(i);
            String tag = local(el.getTagName());
            if ("lineargradient".equals(tag) || "radialgradient".equals(tag)) {
                String id = attr(el, "id").trim();
                if (!id.isEmpty()) byId.put(id, el);
            }
        }
        for (Map.Entry<String, Element> e : byId.entrySet()) {
            GradientDef g = new GradientDef();
            Map<String, String> sa = new HashMap<>();
            List<Stop> stops = new ArrayList<>();
            Element cur = e.getValue();
            int guard = 0;
            while (cur != null && guard++ < 10) {
                String tag = local(cur.getTagName());
                if (guard == 1) g.radial = "radialgradient".equals(tag);
                for (String k : new String[]{"gradientUnits", "x1", "y1", "x2", "y2", "cx", "cy", "r"}) {
                    if (!sa.containsKey(k)) {
                        String v = attr(cur, k);
                        if (v != null && !v.trim().isEmpty()) sa.put(k, v);
                    }
                }
                if (stops.isEmpty()) stops = parseStops(cur);
                String href = attr(cur, "href");
                if (href.trim().isEmpty()) href = attr(cur, "xlink:href");
                String ref = refId(href);
                cur = ref.isEmpty() ? null : byId.get(ref);
            }
            g.userSpace = "userSpaceOnUse".equalsIgnoreCase(sa.get("gradientUnits"));
            g.x1 = fraction(sa.get("x1"), 0f);
            g.y1 = fraction(sa.get("y1"), 0f);
            g.x2 = fraction(sa.get("x2"), 1f);
            g.y2 = fraction(sa.get("y2"), 0f);
            g.cx = fraction(sa.get("cx"), 0.5f);
            g.cy = fraction(sa.get("cy"), 0.5f);
            g.r = fraction(sa.get("r"), 0.5f);
            g.stops = stops;
            out.put(e.getKey(), g);
        }
        return out;
    }

    private static List<Stop> parseStops(Element grad) {
        List<Stop> stops = new ArrayList<>();
        NodeList kids = grad.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            Node n = kids.item(i);
            if (!(n instanceof Element)) continue;
            Element el = (Element) n;
            if (!"stop".equals(local(el.getTagName()))) continue;
            Map<String, String> style = parseDecl(attr(el, "style"));
            String os = attr(el, "offset");
            if (os.trim().isEmpty()) os = style.get("offset");
            String cs = attr(el, "stop-color");
            if (cs.trim().isEmpty()) cs = style.get("stop-color");
            Integer col = parseColor(cs, Color.BLACK);
            if (col == null) col = Color.BLACK;
            String so = attr(el, "stop-opacity");
            if (so.trim().isEmpty()) so = style.get("stop-opacity");
            float sop = 1f;
            if (so != null && !so.trim().isEmpty()) sop = clamp01(parseFloat(so, 1f));
            int a = Math.round(Color.alpha(col) * sop);
            col = Color.argb(a, Color.red(col), Color.green(col), Color.blue(col));
            Stop s = new Stop();
            s.pos = clamp01(fraction(os, 0f));
            s.color = col;
            stops.add(s);
        }
        return stops;
    }

    private static String refId(String value) {
        if (value == null) return "";
        String s = value.trim();
        if (s.startsWith("url(")) return urlId(s);
        if (s.startsWith("#")) s = s.substring(1);
        int i = s.indexOf(')');
        if (i >= 0) s = s.substring(0, i);
        s = s.replace("\"", "").replace("'", "").trim();
        return s;
    }

    private static String urlId(String value) {
        if (value == null) return "";
        String s = value.trim();
        int l = s.indexOf('(');
        int r = s.indexOf(')');
        if (l < 0 || r < l + 1) return "";
        s = s.substring(l + 1, r).trim().replace("\"", "").replace("'", "").trim();
        if (s.startsWith("#")) s = s.substring(1);
        int sp = s.indexOf(' ');
        if (sp > 0) s = s.substring(0, sp);
        return s;
    }

    // ---------------------------------------------------------------- style

    private static final class Style {
        Integer fill;
        boolean fillPresent;
        String fillRef;
        Integer stroke;
        String strokeRef;
        float strokeWidth = -1f;
        float opacity = 1f;
        float fillOpacity = 1f;
        float strokeOpacity = 1f;
        boolean evenOdd;
        boolean hidden;
        Style copy() {
            Style s = new Style();
            s.fill = fill; s.fillPresent = fillPresent; s.fillRef = fillRef;
            s.stroke = stroke; s.strokeRef = strokeRef; s.strokeWidth = strokeWidth;
            s.opacity = opacity; s.fillOpacity = fillOpacity; s.strokeOpacity = strokeOpacity;
            s.evenOdd = evenOdd; s.hidden = hidden;
            return s;
        }
    }

    private static Style resolve(Element el, String tag, List<CssRule> css, Style inherited) {
        Style s = inherited.copy();
        float parentOp = inherited.opacity;
        float parentFillOp = inherited.fillOpacity;
        float parentStrokeOp = inherited.strokeOpacity;
        s.opacity = 1f;
        s.fillOpacity = 1f;
        s.strokeOpacity = 1f;
        s.hidden = false;

        // 1) presentation attributes
        applyAttr(s, "fill", attr(el, "fill"));
        applyAttr(s, "stroke", attr(el, "stroke"));
        applyAttr(s, "stroke-width", attr(el, "stroke-width"));
        applyAttr(s, "opacity", attr(el, "opacity"));
        applyAttr(s, "fill-opacity", attr(el, "fill-opacity"));
        applyAttr(s, "stroke-opacity", attr(el, "stroke-opacity"));
        applyAttr(s, "fill-rule", attr(el, "fill-rule"));
        applyAttr(s, "display", attr(el, "display"));
        applyAttr(s, "visibility", attr(el, "visibility"));

        // 2) stylesheet rules (class, id and tag selectors)
        for (CssRule r : css) {
            if (!r.matches(el, tag)) continue;
            for (Map.Entry<String, String> e : r.decl.entrySet()) {
                applyProp(s, e.getKey(), e.getValue());
            }
        }
        // 3) inline style wins
        Map<String, String> inline = parseDecl(attr(el, "style"));
        for (Map.Entry<String, String> e : inline.entrySet()) {
            applyProp(s, e.getKey(), e.getValue());
        }

        s.opacity = clamp01(parentOp * clamp01(s.opacity));
        s.fillOpacity = clamp01(parentFillOp * clamp01(s.fillOpacity));
        s.strokeOpacity = clamp01(parentStrokeOp * clamp01(s.strokeOpacity));
        return s;
    }

    private static void applyAttr(Style s, String prop, String value) {
        if (value == null || value.trim().isEmpty()) return;
        applyProp(s, prop, value);
    }

    private static void applyProp(Style s, String prop, String value) {
        if (prop == null || value == null) return;
        String p = prop.trim().toLowerCase(Locale.US);
        String v = value.trim();
        if (p.isEmpty() || v.isEmpty()) return;
        if ("fill".equals(p)) {
            if (v.toLowerCase(Locale.US).startsWith("url(")) {
                // Keep the inherited fill as a solid fallback if the gradient cannot be built.
                s.fillRef = urlId(v);
                s.fillPresent = true;
            } else if ("none".equalsIgnoreCase(v) || "transparent".equalsIgnoreCase(v)) {
                s.fill = null;
                s.fillRef = null;
                s.fillPresent = true;
            } else {
                Integer c = parseColor(v, null);
                if (c != null) {
                    s.fill = c;
                    s.fillRef = null;
                    s.fillPresent = true;
                }
            }
        } else if ("stroke".equals(p)) {
            if (v.toLowerCase(Locale.US).startsWith("url(")) {
                // Keep the inherited stroke as a solid fallback if the gradient cannot be built.
                s.strokeRef = urlId(v);
            } else if ("none".equalsIgnoreCase(v) || "transparent".equalsIgnoreCase(v)) {
                s.stroke = null;
                s.strokeRef = null;
            } else {
                Integer c = parseColor(v, null);
                if (c != null) {
                    s.stroke = c;
                    s.strokeRef = null;
                }
            }
        } else if ("stroke-width".equals(p)) {
            s.strokeWidth = len(v, 1f);
        } else if ("opacity".equals(p)) {
            s.opacity = clamp01(parseFloat(v, 1f));
        } else if ("fill-opacity".equals(p)) {
            s.fillOpacity = clamp01(parseFloat(v, 1f));
        } else if ("stroke-opacity".equals(p)) {
            s.strokeOpacity = clamp01(parseFloat(v, 1f));
        } else if ("fill-rule".equals(p)) {
            s.evenOdd = v.toLowerCase(Locale.US).contains("evenodd");
        } else if ("display".equals(p)) {
            if ("none".equalsIgnoreCase(v)) s.hidden = true;
        } else if ("visibility".equals(p)) {
            if ("hidden".equalsIgnoreCase(v) || "collapse".equalsIgnoreCase(v)) s.hidden = true;
        }
    }

    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }
    private static float parseFloat(String s, float fb) {
        if (s == null) return fb;
        try { return Float.parseFloat(s.trim().replaceAll("[^0-9.+-eE]", "")); }
        catch (Exception e) { return fb; }
    }

    private static Integer parseColor(String raw, Integer fb) {
        if (raw == null) return fb;
        String v = raw.trim().toLowerCase(Locale.US);
        if (v.isEmpty() || "none".equals(v) || "transparent".equals(v)) return null;
        if ("currentcolor".equals(v) || "inherit".equals(v)) return fb;
        Integer named = NAMED.get(v);
        if (named != null) return named;
        try {
            if (v.startsWith("#")) {
                String h = v.substring(1);
                if (h.length() == 4) {
                    h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1)
                            + h.charAt(2) + h.charAt(2) + h.charAt(3) + h.charAt(3);
                }
                if (h.length() == 3) {
                    h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
                }
                if (h.length() == 6) return Color.parseColor("#" + h);
                if (h.length() == 8) {
                    int rgb = (int) Long.parseLong(h.substring(0, 6), 16);
                    int a = (int) Long.parseLong(h.substring(6, 8), 16);
                    return Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
                }
                return fb;
            }
            if (v.startsWith("rgb")) {
                int l = v.indexOf('('), r = v.indexOf(')');
                if (l < 0 || r < l) return fb;
                String[] p = v.substring(l + 1, r).split("[,/\\s]+");
                List<Float> vals = new ArrayList<>();
                for (String x : p) {
                    if (x.trim().isEmpty()) continue;
                    if (x.trim().endsWith("%")) vals.add(parseFloat(x, 0f) * 2.55f);
                    else vals.add(parseFloat(x, 0f));
                }
                if (vals.size() >= 3) {
                    int a = vals.size() >= 4 ? Math.round(clamp01(vals.get(3)) * 255f) : 255;
                    return Color.argb(a, Math.round(vals.get(0)), Math.round(vals.get(1)), Math.round(vals.get(2)));
                }
                return fb;
            }
        } catch (Throwable ignored) { }
        return fb;
    }

    // ---------------------------------------------------------------- transforms

    private static Matrix parseTransform(String value) {
        Matrix m = new Matrix();
        if (value == null || value.trim().isEmpty()) return m;
        Matcher f = FN.matcher(value);
        while (f.find()) {
            String fn = f.group(1).toLowerCase(Locale.US);
            String[] raw = f.group(2).trim().split("[\\s,]+");
            List<Float> p = new ArrayList<>();
            for (String r : raw) if (!r.trim().isEmpty()) p.add(len(r, 0f));
            Matrix t = new Matrix();
            switch (fn) {
                case "translate": {
                    float tx = p.size() > 0 ? p.get(0) : 0f;
                    float ty = p.size() > 1 ? p.get(1) : 0f;
                    t.setTranslate(tx, ty);
                    break;
                }
                case "scale": {
                    float sx = p.size() > 0 ? p.get(0) : 1f;
                    float sy = p.size() > 1 ? p.get(1) : sx;
                    t.setScale(sx, sy);
                    break;
                }
                case "rotate": {
                    float a = p.size() > 0 ? p.get(0) : 0f;
                    if (p.size() >= 3) t.setRotate(a, p.get(1), p.get(2));
                    else t.setRotate(a);
                    break;
                }
                case "matrix": {
                    if (p.size() >= 6) {
                        t.setValues(new float[]{p.get(0), p.get(2), p.get(4),
                                p.get(1), p.get(3), p.get(5), 0f, 0f, 1f});
                    }
                    break;
                }
                case "skewx": t.setSkew(p.size() > 0 ? p.get(0) : 0f, 0f); break;
                case "skewy": t.setSkew(0f, p.size() > 0 ? p.get(0) : 0f); break;
                default: break;
            }
            m.preConcat(t);
        }
        return m;
    }

    private static String attr(Element el, String name) {
        if (el == null || !el.hasAttribute(name)) return "";
        String v = el.getAttribute(name);
        return v == null ? "" : v;
    }

    // ---------------------------------------------------------------- drawing

    private static Shader makeShader(GradientDef g, RectF b) {
        int n = g.stops.size();
        if (n == 0) return null;
        int[] colors = new int[n];
        float[] pos = new float[n];
        float last = 0f;
        for (int i = 0; i < n; i++) {
            Stop s = g.stops.get(i);
            colors[i] = s.color;
            float p = clamp01(s.pos);
            if (p < last) p = last;
            pos[i] = p;
            last = p;
        }
        if (n == 1) {
            colors = new int[]{colors[0], colors[0]};
            pos = new float[]{0f, 1f};
        }
        try {
            if (g.radial) {
                float cx, cy, r;
                if (g.userSpace) {
                    cx = g.cx; cy = g.cy; r = g.r;
                } else {
                    cx = b.left + g.cx * b.width();
                    cy = b.top + g.cy * b.height();
                    r = g.r * Math.max(b.width(), b.height());
                }
                if (r <= 0.01f) r = 0.01f;
                return new RadialGradient(cx, cy, r, colors, pos, Shader.TileMode.CLAMP);
            }
            float x1, y1, x2, y2;
            if (g.userSpace) {
                x1 = g.x1; y1 = g.y1; x2 = g.x2; y2 = g.y2;
            } else {
                x1 = b.left + g.x1 * b.width();
                y1 = b.top + g.y1 * b.height();
                x2 = b.left + g.x2 * b.width();
                y2 = b.top + g.y2 * b.height();
            }
            if (Math.abs(x1 - x2) < 0.001f && Math.abs(y1 - y2) < 0.001f) x2 = x1 + 1f;
            return new LinearGradient(x1, y1, x2, y2, colors, pos, Shader.TileMode.CLAMP);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void drawNode(Element el, Canvas canvas, Paint fillPaint, Paint strokePaint,
                                 List<CssRule> css, Map<String, Element> ids,
                                 Map<String, GradientDef> gradients, Style parentStyle,
                                 Matrix base, Matrix parentMatrix, int[] drawn, int depth) {
        if (depth > 48) return;
        String tag = local(el.getTagName());
        if ("defs".equals(tag) || "style".equals(tag) || "title".equals(tag) || "desc".equals(tag)
                || "metadata".equals(tag) || "clippath".equals(tag) || "mask".equals(tag)
                || "lineargradient".equals(tag) || "radialgradient".equals(tag)
                || "pattern".equals(tag) || "filter".equals(tag) || "script".equals(tag)) {
            return;
        }
        Style style = resolve(el, tag, css, parentStyle);
        if (style.hidden) return;
        Matrix local = parseTransform(attr(el, "transform"));
        // 1.38: total = parent * local (child transform first, then its ancestors).
        Matrix total = new Matrix(local);
        total.postConcat(parentMatrix);

        if ("use".equals(tag)) {
            String href = attr(el, "href");
            if (href.trim().isEmpty()) href = attr(el, "xlink:href");
            String id = refId(href);
            Element target = id.isEmpty() ? null : ids.get(id);
            if (target != null) {
                float ux = len(attr(el, "x"), 0f), uy = len(attr(el, "y"), 0f);
                Matrix t = new Matrix();
                t.setTranslate(ux, uy);
                t.postConcat(total);
                drawNode(target, canvas, fillPaint, strokePaint, css, ids, gradients,
                        style, base, t, drawn, depth + 1);
            }
            return;
        }

        if ("image".equals(tag)) {
            drawEmbeddedImage(el, canvas, style, base, total, drawn);
            return;
        }

        if ("g".equals(tag) || "svg".equals(tag) || "a".equals(tag) || "switch".equals(tag)
                || "symbol".equals(tag)) {
            NodeList kids = el.getChildNodes();
            for (int i = 0; i < kids.getLength(); i++) {
                Node n = kids.item(i);
                if (n instanceof Element) {
                    drawNode((Element) n, canvas, fillPaint, strokePaint, css, ids, gradients,
                            style, base, total, drawn, depth + 1);
                }
            }
            return;
        }

        Path path = shapePath(el, tag);
        if (path == null) return;
        if (style.evenOdd) path.setFillType(Path.FillType.EVEN_ODD);
        // 1.38: pixel = base(total(p)) — user-space transform first, then viewBox mapping.
        Matrix drawM = new Matrix(total);
        drawM.postConcat(base);
        canvas.save();
        canvas.setMatrix(drawM);
        RectF bounds = null;
        float fillAlpha = style.opacity * style.fillOpacity;
        float strokeAlpha = style.opacity * style.strokeOpacity;

        boolean hasGradientFill = style.fillRef != null && gradients.containsKey(style.fillRef);
        if (style.fillPresent && (style.fill != null || hasGradientFill)) {
            Shader sh = null;
            if (hasGradientFill) {
                bounds = new RectF();
                path.computeBounds(bounds, true);
                sh = makeShader(gradients.get(style.fillRef), bounds);
            }
            if (sh != null) {
                fillPaint.setColor(Color.BLACK);
                fillPaint.setAlpha(Math.round(clamp01(fillAlpha) * 255f));
                fillPaint.setShader(sh);
                canvas.drawPath(path, fillPaint);
                fillPaint.setShader(null);
                drawn[0]++;
            } else if (style.fill != null) {
                fillPaint.setShader(null);
                fillPaint.setColor(style.fill);
                fillPaint.setAlpha(Math.round(clamp01(fillAlpha) * Color.alpha(style.fill)));
                fillPaint.setStyle(Paint.Style.FILL);
                canvas.drawPath(path, fillPaint);
                drawn[0]++;
            }
        }

        boolean hasGradientStroke = style.strokeRef != null && gradients.containsKey(style.strokeRef);
        if (style.stroke != null || hasGradientStroke) {
            Shader sh = null;
            if (hasGradientStroke) {
                if (bounds == null) {
                    bounds = new RectF();
                    path.computeBounds(bounds, true);
                }
                sh = makeShader(gradients.get(style.strokeRef), bounds);
            }
            strokePaint.setStrokeWidth(style.strokeWidth > 0 ? style.strokeWidth : 1f);
            if (sh != null) {
                strokePaint.setColor(Color.BLACK);
                strokePaint.setAlpha(Math.round(clamp01(strokeAlpha) * 255f));
                strokePaint.setShader(sh);
                canvas.drawPath(path, strokePaint);
                strokePaint.setShader(null);
                drawn[0]++;
            } else if (style.stroke != null) {
                strokePaint.setShader(null);
                strokePaint.setColor(style.stroke);
                strokePaint.setAlpha(Math.round(clamp01(strokeAlpha) * Color.alpha(style.stroke)));
                canvas.drawPath(path, strokePaint);
                drawn[0]++;
            }
        }
        canvas.restore();
    }

    private static void drawEmbeddedImage(Element el, Canvas canvas, Style style,
                                          Matrix base, Matrix total, int[] drawn) {
        try {
            String href = attr(el, "href");
            if (href.trim().isEmpty()) href = attr(el, "xlink:href");
            href = href.trim();
            if (!href.startsWith("data:")) return;
            int comma = href.indexOf(',');
            if (comma <= 0) return;
            String meta = href.substring(0, comma).toLowerCase(Locale.US);
            if (!meta.contains("base64")) return;
            byte[] bytes = Base64.decode(href.substring(comma + 1), Base64.DEFAULT);
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp == null) return;
            float x = len(attr(el, "x"), 0f), y = len(attr(el, "y"), 0f);
            float w = len(attr(el, "width"), bmp.getWidth());
            float h = len(attr(el, "height"), bmp.getHeight());
            if (w <= 0) w = bmp.getWidth();
            if (h <= 0) h = bmp.getHeight();
            Matrix drawM = new Matrix(total);
            drawM.postConcat(base);
            canvas.save();
            canvas.setMatrix(drawM);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setAlpha(Math.round(clamp01(style.opacity * style.fillOpacity) * 255f));
            canvas.drawBitmap(bmp, null, new RectF(x, y, x + w, y + h), p);
            canvas.restore();
            drawn[0]++;
        } catch (Throwable ignored) { }
    }

    private static Path shapePath(Element el, String tag) {
        try {
            switch (tag) {
                case "path": {
                    String d = attr(el, "d");
                    if (d.trim().isEmpty()) return null;
                    return PathParser.createPathFromPathData(d);
                }
                case "rect": {
                    float x = len(attr(el, "x"), 0f), y = len(attr(el, "y"), 0f);
                    float w = len(attr(el, "width"), 0f), h = len(attr(el, "height"), 0f);
                    if (w <= 0 || h <= 0) return null;
                    float rx = len(attr(el, "rx"), -1f), ry = len(attr(el, "ry"), -1f);
                    if (rx < 0) rx = ry < 0 ? 0f : ry;
                    if (ry < 0) ry = rx;
                    Path p = new Path();
                    if (rx <= 0 && ry <= 0) p.addRect(x, y, x + w, y + h, Path.Direction.CW);
                    else p.addRoundRect(new RectF(x, y, x + w, y + h), rx, ry, Path.Direction.CW);
                    return p;
                }
                case "circle": {
                    float cx = len(attr(el, "cx"), 0f), cy = len(attr(el, "cy"), 0f);
                    float r = len(attr(el, "r"), 0f);
                    if (r <= 0) return null;
                    Path p = new Path();
                    p.addCircle(cx, cy, r, Path.Direction.CW);
                    return p;
                }
                case "ellipse": {
                    float cx = len(attr(el, "cx"), 0f), cy = len(attr(el, "cy"), 0f);
                    float rx = len(attr(el, "rx"), 0f), ry = len(attr(el, "ry"), 0f);
                    if (rx <= 0 || ry <= 0) return null;
                    Path p = new Path();
                    p.addOval(new RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW);
                    return p;
                }
                case "line": {
                    float x1 = len(attr(el, "x1"), 0f), y1 = len(attr(el, "y1"), 0f);
                    float x2 = len(attr(el, "x2"), 0f), y2 = len(attr(el, "y2"), 0f);
                    Path p = new Path();
                    p.moveTo(x1, y1);
                    p.lineTo(x2, y2);
                    return p;
                }
                case "polygon":
                case "polyline": {
                    String pts = attr(el, "points");
                    if (pts.trim().isEmpty()) return null;
                    String[] raw = pts.trim().split("[\\s,]+");
                    List<Float> vals = new ArrayList<>();
                    for (String r : raw) if (!r.trim().isEmpty()) vals.add(len(r, 0f));
                    if (vals.size() < 4) return null;
                    Path p = new Path();
                    p.moveTo(vals.get(0), vals.get(1));
                    for (int i = 2; i + 1 < vals.size(); i += 2) p.lineTo(vals.get(i), vals.get(i + 1));
                    if ("polygon".equals(tag)) p.close();
                    return p;
                }
                default:
                    return null;
            }
        } catch (Throwable ignored) {
            return null;
        }
    }
}
