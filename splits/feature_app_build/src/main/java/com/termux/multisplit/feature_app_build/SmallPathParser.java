package com.termux.multisplit.feature_app_build;

import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small self-contained SVG pathData parser for Android vector drawables.
 * Supports M/m, L/l, H/h, V/v, C/c, S/s, Q/q, T/t, A/a and Z/z, which covers
 * the Material Icons archive and regular vector XML. Arcs are approximated
 * with cubic Beziers and support elliptical radii and x-axis rotation.
 */
final class SmallPathParser {
    private static final Pattern TOKEN = Pattern.compile(
        "[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\\d*\\.\\d+|\\d+\\.?)(?:[eE][-+]?\\d+)?");

    private SmallPathParser() {
    }

    static Path parse(String data) {
        if (data == null) return null;
        data = data.trim();
        if (data.isEmpty()) return null;
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(data);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        if (tokens.isEmpty()) return null;

        Path path = new Path();
        float cx = 0f;
        float cy = 0f;
        float sx = 0f;
        float sy = 0f;
        float lastCubicX = 0f;
        float lastCubicY = 0f;
        float lastQuadX = 0f;
        float lastQuadY = 0f;
        char lastCmd = 0;
        char cmd = 0;
        int index = 0;

        try {
            while (index < tokens.size()) {
                String token = tokens.get(index);
                if (isCommand(token)) {
                    cmd = token.charAt(0);
                    index++;
                } else if (cmd == 0) {
                    return null;
                }

                if (cmd == 'Z' || cmd == 'z') {
                    path.close();
                    cx = sx;
                    cy = sy;
                    lastCmd = cmd;
                    cmd = 0;
                    continue;
                }

                char upper = Character.toUpperCase(cmd);
                boolean relative = Character.isLowerCase(cmd);
                int need;
                switch (upper) {
                    case 'M':
                    case 'L':
                    case 'T':
                        need = 2;
                        break;
                    case 'H':
                    case 'V':
                        need = 1;
                        break;
                    case 'C':
                        need = 6;
                        break;
                    case 'S':
                    case 'Q':
                        need = 4;
                        break;
                    case 'A':
                        need = 7;
                        break;
                    default:
                        return null;
                }
                if (index + need > tokens.size()) return null;

                if (upper == 'M') {
                    float x = number(tokens.get(index));
                    float y = number(tokens.get(index + 1));
                    index += 2;
                    if (relative) {
                        x += cx;
                        y += cy;
                    }
                    path.moveTo(x, y);
                    cx = x;
                    cy = y;
                    sx = x;
                    sy = y;
                    lastCmd = cmd;
                    cmd = relative ? 'l' : 'L';
                } else if (upper == 'L') {
                    float x = number(tokens.get(index));
                    float y = number(tokens.get(index + 1));
                    index += 2;
                    if (relative) {
                        x += cx;
                        y += cy;
                    }
                    path.lineTo(x, y);
                    cx = x;
                    cy = y;
                    lastCmd = cmd;
                } else if (upper == 'H') {
                    float x = number(tokens.get(index));
                    index++;
                    if (relative) x += cx;
                    path.lineTo(x, cy);
                    cx = x;
                    lastCmd = cmd;
                } else if (upper == 'V') {
                    float y = number(tokens.get(index));
                    index++;
                    if (relative) y += cy;
                    path.lineTo(cx, y);
                    cy = y;
                    lastCmd = cmd;
                } else if (upper == 'C') {
                    float x1 = number(tokens.get(index));
                    float y1 = number(tokens.get(index + 1));
                    float x2 = number(tokens.get(index + 2));
                    float y2 = number(tokens.get(index + 3));
                    float x = number(tokens.get(index + 4));
                    float y = number(tokens.get(index + 5));
                    index += 6;
                    if (relative) {
                        x1 += cx;
                        y1 += cy;
                        x2 += cx;
                        y2 += cy;
                        x += cx;
                        y += cy;
                    }
                    path.cubicTo(x1, y1, x2, y2, x, y);
                    lastCubicX = x2;
                    lastCubicY = y2;
                    cx = x;
                    cy = y;
                    lastCmd = cmd;
                } else if (upper == 'S') {
                    float x2 = number(tokens.get(index));
                    float y2 = number(tokens.get(index + 1));
                    float x = number(tokens.get(index + 2));
                    float y = number(tokens.get(index + 3));
                    index += 4;
                    if (relative) {
                        x2 += cx;
                        y2 += cy;
                        x += cx;
                        y += cy;
                    }
                    char prevUpper = Character.toUpperCase(lastCmd);
                    float x1 = (prevUpper == 'C' || prevUpper == 'S')
                        ? 2f * cx - lastCubicX : cx;
                    float y1 = (prevUpper == 'C' || prevUpper == 'S')
                        ? 2f * cy - lastCubicY : cy;
                    path.cubicTo(x1, y1, x2, y2, x, y);
                    lastCubicX = x2;
                    lastCubicY = y2;
                    cx = x;
                    cy = y;
                    lastCmd = cmd;
                } else if (upper == 'Q') {
                    float x1 = number(tokens.get(index));
                    float y1 = number(tokens.get(index + 1));
                    float x = number(tokens.get(index + 2));
                    float y = number(tokens.get(index + 3));
                    index += 4;
                    if (relative) {
                        x1 += cx;
                        y1 += cy;
                        x += cx;
                        y += cy;
                    }
                    path.quadTo(x1, y1, x, y);
                    lastQuadX = x1;
                    lastQuadY = y1;
                    cx = x;
                    cy = y;
                    lastCmd = cmd;
                } else if (upper == 'T') {
                    float x = number(tokens.get(index));
                    float y = number(tokens.get(index + 1));
                    index += 2;
                    if (relative) {
                        x += cx;
                        y += cy;
                    }
                    char prevUpper = Character.toUpperCase(lastCmd);
                    float x1 = (prevUpper == 'Q' || prevUpper == 'T')
                        ? 2f * cx - lastQuadX : cx;
                    float y1 = (prevUpper == 'Q' || prevUpper == 'T')
                        ? 2f * cy - lastQuadY : cy;
                    path.quadTo(x1, y1, x, y);
                    lastQuadX = x1;
                    lastQuadY = y1;
                    cx = x;
                    cy = y;
                    lastCmd = cmd;
                } else if (upper == 'A') {
                    float rx = Math.abs(number(tokens.get(index)));
                    float ry = Math.abs(number(tokens.get(index + 1)));
                    float rotation = number(tokens.get(index + 2));
                    boolean largeArc = number(tokens.get(index + 3)) != 0f;
                    boolean sweep = number(tokens.get(index + 4)) != 0f;
                    float x = number(tokens.get(index + 5));
                    float y = number(tokens.get(index + 6));
                    index += 7;
                    if (relative) {
                        x += cx;
                        y += cy;
                    }
                    if (rx == 0f || ry == 0f) {
                        path.lineTo(x, y);
                    } else {
                        arcToCubics(path, cx, cy, rx, ry, rotation, largeArc, sweep, x, y);
                    }
                    cx = x;
                    cy = y;
                    lastCmd = cmd;
                }
            }
        } catch (Exception exception) {
            return null;
        }
        return path;
    }

    private static void arcToCubics(Path path, float x1, float y1, float rx, float ry,
                                    float rotationDegrees, boolean largeArc, boolean sweep,
                                    float x2, float y2) {
        if (x1 == x2 && y1 == y2) return;
        double phi = Math.toRadians(rotationDegrees % 360.0);
        double cosPhi = Math.cos(phi);
        double sinPhi = Math.sin(phi);
        double dx2 = (x1 - x2) / 2.0;
        double dy2 = (y1 - y2) / 2.0;
        double x1p = cosPhi * dx2 + sinPhi * dy2;
        double y1p = -sinPhi * dx2 + cosPhi * dy2;

        double rxD = rx;
        double ryD = ry;
        double lambda = (x1p * x1p) / (rxD * rxD) + (y1p * y1p) / (ryD * ryD);
        if (lambda > 1.0) {
            double scale = Math.sqrt(lambda);
            rxD *= scale;
            ryD *= scale;
        }

        double sign = (largeArc != sweep) ? 1.0 : -1.0;
        double numerator = rxD * rxD * ryD * ryD
            - rxD * rxD * y1p * y1p
            - ryD * ryD * x1p * x1p;
        double denominator = rxD * rxD * y1p * y1p + ryD * ryD * x1p * x1p;
        double coef = denominator <= 0.0 ? 0.0
            : sign * Math.sqrt(Math.max(0.0, numerator / denominator));
        double cxp = coef * (rxD * y1p / ryD);
        double cyp = coef * (-ryD * x1p / rxD);

        double centerX = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2.0;
        double centerY = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2.0;

        double ux = (x1p - cxp) / rxD;
        double uy = (y1p - cyp) / ryD;
        double vx = (-x1p - cxp) / rxD;
        double vy = (-y1p - cyp) / ryD;
        double startAngle = Math.atan2(uy, ux);
        double deltaAngle = Math.atan2(ux * vy - uy * vx, ux * vx + uy * vy);
        if (!sweep && deltaAngle > 0) deltaAngle -= 2 * Math.PI;
        if (sweep && deltaAngle < 0) deltaAngle += 2 * Math.PI;

        int segments = Math.max(1, (int) Math.ceil(Math.abs(deltaAngle) / (Math.PI / 2.0)));
        double segmentAngle = deltaAngle / segments;
        double alpha = (4.0 / 3.0) * Math.tan(segmentAngle / 4.0);

        double t1 = startAngle;
        for (int i = 0; i < segments; i++) {
            double t2 = t1 + segmentAngle;
            double cos1 = Math.cos(t1);
            double sin1 = Math.sin(t1);
            double cos2 = Math.cos(t2);
            double sin2 = Math.sin(t2);

            double p1x = centerX + cosPhi * rxD * cos1 - sinPhi * ryD * sin1;
            double p1y = centerY + sinPhi * rxD * cos1 + cosPhi * ryD * sin1;
            double p2x = centerX + cosPhi * rxD * cos2 - sinPhi * ryD * sin2;
            double p2y = centerY + sinPhi * rxD * cos2 + cosPhi * ryD * sin2;

            double c1x = p1x + alpha * (-cosPhi * rxD * sin1 - sinPhi * ryD * cos1);
            double c1y = p1y + alpha * (-sinPhi * rxD * sin1 + cosPhi * ryD * cos1);
            double c2x = p2x - alpha * (-cosPhi * rxD * sin2 - sinPhi * ryD * cos2);
            double c2y = p2y - alpha * (-sinPhi * rxD * sin2 + cosPhi * ryD * cos2);

            path.cubicTo((float) c1x, (float) c1y, (float) c2x, (float) c2y,
                (float) p2x, (float) p2y);
            t1 = t2;
        }
    }

    private static boolean isCommand(String token) {
        return token.length() == 1 && "MmLlHhVvCcSsQqTtAaZz".indexOf(token.charAt(0)) >= 0;
    }

    private static float number(String token) {
        return Float.parseFloat(token);
    }
}
