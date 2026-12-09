package com.sadiqtbh.anywhere;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Walks along a polyline at a given distance per step. Pure Java so it can be unit tested.
 * When loops > 1 the route is travelled back and forth (round trip) the given number of times.
 */
public class RouteWalker {
    private final List<double[]> route;
    private final int loops;
    private int seg = 0;
    private double segProgress = 0;
    private int loopDone = 0;
    private boolean finished = false;
    private double travelled = 0;
    private final double total;
    private double lat, lng, bearing;

    public RouteWalker(List<double[]> points, int loops) {
        if (points.size() < 2) throw new IllegalArgumentException("Route needs at least 2 points");
        this.route = new ArrayList<>(points);
        this.loops = Math.max(1, loops);
        this.total = GeoUtil.pathLength(route) * this.loops;
        lat = route.get(0)[0];
        lng = route.get(0)[1];
        updatePosition();
    }

    /** Moves the given number of meters forward. */
    public void advance(double meters) {
        if (finished || meters <= 0) return;
        double move = meters;
        while (move > 0 && !finished) {
            double[] a = route.get(seg), b = route.get(seg + 1);
            double len = GeoUtil.distance(a[0], a[1], b[0], b[1]);
            double left = len - segProgress;
            if (move < left - 1e-6) {
                segProgress += move;
                travelled += move;
                move = 0;
            } else {
                move -= left;
                travelled += left;
                seg++;
                segProgress = 0;
                if (seg >= route.size() - 1) {
                    loopDone++;
                    if (loopDone < loops) {
                        Collections.reverse(route);
                        seg = 0;
                    } else {
                        finished = true;
                        double[] end = route.get(route.size() - 1);
                        lat = end[0];
                        lng = end[1];
                        travelled = total;
                        return;
                    }
                }
            }
        }
        updatePosition();
    }

    private void updatePosition() {
        double[] a = route.get(seg), b = route.get(seg + 1);
        bearing = GeoUtil.bearing(a[0], a[1], b[0], b[1]);
        if (segProgress <= 0) {
            lat = a[0];
            lng = a[1];
        } else {
            double[] p = GeoUtil.destination(a[0], a[1], bearing, segProgress);
            lat = p[0];
            lng = p[1];
        }
    }

    public boolean isFinished() { return finished; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public double getBearing() { return bearing; }
    public double getTotal() { return total; }
    public double getRemaining() { return Math.max(0, total - travelled); }
    public int getLoopDone() { return loopDone; }
}
