package io.github.ybshayu.ns.ui;

import android.graphics.Path;

/**
 * SVG path data parser for the icon/arrow set recovered from the frozen HTML
 * prototype. Supports M m L l H h V v C c A a Z z, including implicit
 * coordinate repetition (M -> lineto) and endpoint arc conversion to cubics.
 */
public final class PathParser {

    private PathParser() {
    }

    public static Path parse(String d) {
        Path p = new Path();
        Cur cur = new Cur(d);
        float x = 0, y = 0, sx = 0, sy = 0;
        char cmd = 0;
        while (cur.pos < d.length()) {
            char c = d.charAt(cur.pos);
            // Skip separators so a command letter after whitespace is not
            // mistaken for the start of a number (e.g. "M32 82 L32 48").
            if (c == ' ' || c == ',' || c == '\n' || c == '\r' || c == '\t') {
                cur.pos++;
                continue;
            }
            if (Character.isLetter(c)) {
                cmd = c;
                cur.pos++;
                if (cmd == 'Z' || cmd == 'z') {
                    p.close();
                    x = sx;
                    y = sy;
                    continue;
                }
            }
            boolean rel = Character.isLowerCase(cmd);
            char up = Character.toUpperCase(cmd);
            if (up == 'M') {
                float nx = cur.num(), ny = cur.num();
                if (rel) {
                    x += nx;
                    y += ny;
                } else {
                    x = nx;
                    y = ny;
                }
                sx = x;
                sy = y;
                p.moveTo(x, y);
                cmd = rel ? 'l' : 'L';
            } else if (up == 'L') {
                float nx = cur.num(), ny = cur.num();
                if (rel) {
                    x += nx;
                    y += ny;
                } else {
                    x = nx;
                    y = ny;
                }
                p.lineTo(x, y);
            } else if (up == 'H') {
                float nx = cur.num();
                x = rel ? x + nx : nx;
                p.lineTo(x, y);
            } else if (up == 'V') {
                float ny = cur.num();
                y = rel ? y + ny : ny;
                p.lineTo(x, y);
            } else if (up == 'C') {
                float x1 = cur.num(), y1 = cur.num();
                float x2 = cur.num(), y2 = cur.num();
                float nx = cur.num(), ny = cur.num();
                if (rel) {
                    x1 += x; y1 += y; x2 += x; y2 += y; nx += x; ny += y;
                }
                p.cubicTo(x1, y1, x2, y2, nx, ny);
                x = nx;
                y = ny;
            } else if (up == 'A') {
                float rx = cur.num(), ry = cur.num(), rot = cur.num();
                int large = (int) cur.num();
                int sweep = (int) cur.num();
                float nx = cur.num(), ny = cur.num();
                if (rel) {
                    nx += x;
                    ny += y;
                }
                arcTo(p, x, y, rx, ry, rot, large != 0, sweep != 0, nx, ny);
                x = nx;
                y = ny;
            } else {
                break;
            }
        }
        return p;
    }

    private static final class Cur {
        final String d;
        int pos;

        Cur(String d) {
            this.d = d;
        }

        float num() {
            while (pos < d.length()) {
                char c = d.charAt(pos);
                if (c == ' ' || c == ',' || c == '\n' || c == '\r' || c == '\t') {
                    pos++;
                } else {
                    break;
                }
            }
            int start = pos;
            if (pos < d.length() && (d.charAt(pos) == '-' || d.charAt(pos) == '+')) {
                pos++;
            }
            boolean dot = false;
            while (pos < d.length()) {
                char c = d.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' && !dot) {
                    // SVG allows "1.7.4" = two numbers (1.7 and .4); stop at
                    // the second dot so parseFloat never sees "multiple points".
                    dot = true;
                    pos++;
                } else {
                    break;
                }
            }
            return Float.parseFloat(d.substring(start, pos));
        }
    }

    private static void arcTo(Path p, float x0, float y0, float rx, float ry,
                              float rotDeg, boolean largeArc, boolean sweep,
                              float x1, float y1) {
        if (rx == 0 || ry == 0 || (x0 == x1 && y0 == y1)) {
            p.lineTo(x1, y1);
            return;
        }
        float phi = (float) Math.toRadians(rotDeg);
        float cosP = (float) Math.cos(phi), sinP = (float) Math.sin(phi);
        float dx = (x0 - x1) / 2f, dy = (y0 - y1) / 2f;
        float x1p = cosP * dx + sinP * dy;
        float y1p = -sinP * dx + cosP * dy;
        if (rx < 0) rx = -rx;
        if (ry < 0) ry = -ry;
        float lam = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);
        if (lam > 1) {
            float s = (float) Math.sqrt(lam);
            rx *= s;
            ry *= s;
        }
        float sign = (largeArc != sweep) ? 1 : -1;
        float num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p;
        float den = rx * rx * y1p * y1p + ry * ry * x1p * x1p;
        float co = sign * (float) Math.sqrt(Math.max(0f, num / den));
        float cxp = rx * co * y1p / ry;
        float cyp = -ry * co * x1p / rx;
        float cx = cosP * cxp - sinP * cyp + (x0 + x1) / 2f;
        float cy = sinP * cxp + cosP * cyp + (y0 + y1) / 2f;

        float th1 = angle(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry);
        float dth = angle((x1p - cxp) / rx, (y1p - cyp) / ry,
                (-x1p - cxp) / rx, (-y1p - cyp) / ry);
        if (!sweep && dth > 0) dth -= 2f * (float) Math.PI;
        if (sweep && dth < 0) dth += 2f * (float) Math.PI;

        int segs = (int) Math.ceil(Math.abs(dth) / (float) (Math.PI / 2));
        if (segs < 1) segs = 1;
        float delta = dth / segs;
        float t = 4f / 3f * (float) Math.tan(delta / 4f);
        float th = th1;
        for (int k = 0; k < segs; k++) {
            float th2 = th + delta;
            float c1 = (float) Math.cos(th), s1 = (float) Math.sin(th);
            float c2 = (float) Math.cos(th2), s2 = (float) Math.sin(th2);
            float e2x = cx + rx * c2 * cosP - ry * s2 * sinP;
            float e2y = cy + rx * c2 * sinP + ry * s2 * cosP;
            float d1x = -rx * s1 * cosP - ry * c1 * sinP;
            float d1y = -rx * s1 * sinP + ry * c1 * cosP;
            float d2x = -rx * s2 * cosP - ry * c2 * sinP;
            float d2y = -rx * s2 * sinP + ry * c2 * cosP;
            p.cubicTo(cx + rx * c1 * cosP - ry * s1 * sinP + t * d1x,
                    cy + rx * c1 * sinP + ry * s1 * cosP + t * d1y,
                    e2x - t * d2x, e2y - t * d2y, e2x, e2y);
            th = th2;
        }
    }

    private static float angle(float ux, float uy, float vx, float vy) {
        float dot = ux * vx + uy * vy;
        float len = (float) Math.sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy));
        float a = (float) Math.acos(Math.max(-1f, Math.min(1f, dot / len)));
        if (ux * vy - uy * vx < 0) a = -a;
        return a;
    }
}
