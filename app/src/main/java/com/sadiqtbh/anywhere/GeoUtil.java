package com.sadiqtbh.anywhere;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Plain-Java geodesy helpers (unit tested). */
public final class GeoUtil {
    private GeoUtil() {}

    public static final double EARTH_RADIUS = 6371008.8;
    private static final Pattern LAT_LNG =
            Pattern.compile("^\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*[,;\\s]\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*$");

    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_RADIUS * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static double bearing(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2), dl = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    public static double[] destination(double lat, double lon, double bearingDeg, double meters) {
        double d = meters / EARTH_RADIUS, b = Math.toRadians(bearingDeg);
        double p1 = Math.toRadians(lat), l1 = Math.toRadians(lon);
        double p2 = Math.asin(Math.sin(p1) * Math.cos(d) + Math.cos(p1) * Math.sin(d) * Math.cos(b));
        double l2 = l1 + Math.atan2(Math.sin(b) * Math.sin(d) * Math.cos(p1),
                Math.cos(d) - Math.sin(p1) * Math.sin(p2));
        double lo = Math.toDegrees(l2);
        lo = ((lo + 540) % 360) - 180;
        return new double[]{Math.toDegrees(p2), lo};
    }

    public static double pathLength(List<double[]> pts) {
        double t = 0;
        for (int i = 1; i < pts.size(); i++) {
            double[] a = pts.get(i - 1), b = pts.get(i);
            t += distance(a[0], a[1], b[0], b[1]);
        }
        return t;
    }

    public static String fmtDist(double m) {
        if (m < 1000) return String.format(Locale.US, "%d m", Math.round(m));
        return String.format(Locale.US, "%.2f km", m / 1000.0);
    }

    public static String fmtTime(double sec) {
        long s = Math.round(sec);
        long h = s / 3600, m = (s % 3600) / 60, r = s % 60;
        if (h > 0) return String.format(Locale.US, "%dh %02dm", h, m);
        if (m > 0) return String.format(Locale.US, "%dm %02ds", m, r);
        return String.format(Locale.US, "%ds", r);
    }

    public static String fmtLatLng(double lat, double lng) {
        return String.format(Locale.US, "%.6f, %.6f", lat, lng);
    }

    /** Parses "lat, lng" (or "lat lng"); returns null when invalid. */
    public static double[] parseLatLng(String s) {
        if (s == null) return null;
        Matcher m = LAT_LNG.matcher(s);
        if (!m.matches()) return null;
        double lat = Double.parseDouble(m.group(1));
        double lng = Double.parseDouble(m.group(2));
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null;
        return new double[]{lat, lng};
    }
}
