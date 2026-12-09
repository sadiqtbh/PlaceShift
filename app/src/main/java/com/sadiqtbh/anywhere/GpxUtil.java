package com.sadiqtbh.anywhere;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads and writes GPX files (tracks, routes or waypoints). */
public final class GpxUtil {
    private GpxUtil() {}

    public static List<double[]> parse(InputStream in) throws Exception {
        List<double[]> trk = new ArrayList<>(), rte = new ArrayList<>(), wpt = new ArrayList<>();
        XmlPullParser p = Xml.newPullParser();
        p.setInput(in, null);
        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if ("trkpt".equals(n) || "rtept".equals(n) || "wpt".equals(n)) {
                    String la = p.getAttributeValue(null, "lat");
                    String lo = p.getAttributeValue(null, "lon");
                    if (la != null && lo != null) {
                        double[] pt = {Double.parseDouble(la.trim()), Double.parseDouble(lo.trim())};
                        if ("trkpt".equals(n)) trk.add(pt);
                        else if ("rtept".equals(n)) rte.add(pt);
                        else wpt.add(pt);
                    }
                }
            }
            ev = p.next();
        }
        if (!trk.isEmpty()) return trk;
        if (!rte.isEmpty()) return rte;
        return wpt;
    }

    public static String write(String name, List<double[]> pts) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<gpx version=\"1.1\" creator=\"PlaceShift\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n");
        sb.append("  <trk>\n    <name>").append(escape(name)).append("</name>\n    <trkseg>\n");
        for (double[] p : pts) {
            sb.append(String.format(Locale.US, "      <trkpt lat=\"%.7f\" lon=\"%.7f\"/>\n", p[0], p[1]));
        }
        sb.append("    </trkseg>\n  </trk>\n</gpx>\n");
        return sb.toString();
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
