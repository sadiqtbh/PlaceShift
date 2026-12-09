package com.sadiqtbh.anywhere;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class RouteMathTest {

    @Test
    public void distanceDhakaToChittagongIsAbout215km() {
        double d = GeoUtil.distance(23.8103, 90.4125, 22.3569, 91.7832);
        assertEquals(215_000, d, 5_000);
    }

    @Test
    public void destinationRoundTrip() {
        double[] p = GeoUtil.destination(23.8103, 90.4125, 45, 1000);
        assertEquals(1000, GeoUtil.distance(23.8103, 90.4125, p[0], p[1]), 0.5);
        assertEquals(45, GeoUtil.bearing(23.8103, 90.4125, p[0], p[1]), 0.1);
    }

    @Test
    public void parseLatLng() {
        assertArrayEquals(new double[]{23.81, 90.41}, GeoUtil.parseLatLng(" 23.81, 90.41 "), 1e-9);
        assertArrayEquals(new double[]{-33.86, 151.2}, GeoUtil.parseLatLng("-33.86 151.2"), 1e-9);
        assertNull(GeoUtil.parseLatLng("Dhaka"));
        assertNull(GeoUtil.parseLatLng("95, 10"));
    }

    @Test
    public void walkerMovesExactDistanceAndFinishes() {
        double[] a = {23.80, 90.40};
        double[] b = GeoUtil.destination(a[0], a[1], 90, 1000);
        double[] c = GeoUtil.destination(b[0], b[1], 0, 500);
        RouteWalker w = new RouteWalker(Arrays.asList(a, b, c), 1);
        assertEquals(1500, w.getTotal(), 1);
        w.advance(400);
        assertEquals(400, GeoUtil.distance(a[0], a[1], w.getLat(), w.getLng()), 1);
        assertEquals(90, w.getBearing(), 0.5);
        w.advance(800); // now 200 m along second segment
        assertEquals(200, GeoUtil.distance(b[0], b[1], w.getLat(), w.getLng()), 1);
        assertEquals(300, w.getRemaining(), 1);
        assertFalse(w.isFinished());
        w.advance(10_000);
        assertTrue(w.isFinished());
        assertEquals(0, GeoUtil.distance(c[0], c[1], w.getLat(), w.getLng()), 0.01);
    }

    @Test
    public void walkerLoopsBackAndForth() {
        double[] a = {23.80, 90.40};
        double[] b = GeoUtil.destination(a[0], a[1], 0, 100);
        List<double[]> r = new ArrayList<>(Arrays.asList(a, b));
        RouteWalker w = new RouteWalker(r, 3);
        assertEquals(300, w.getTotal(), 0.5);
        w.advance(150); // out and 50 m back
        assertEquals(50, GeoUtil.distance(b[0], b[1], w.getLat(), w.getLng()), 0.5);
        assertFalse(w.isFinished());
        w.advance(150);
        assertTrue(w.isFinished());
        assertEquals(0, GeoUtil.distance(b[0], b[1], w.getLat(), w.getLng()), 0.5); // 3 legs end at b
    }

    @Test
    public void walkerHandlesSmallSteps() {
        double[] a = {0, 0};
        double[] b = GeoUtil.destination(0, 0, 180, 50);
        RouteWalker w = new RouteWalker(Arrays.asList(a, b, b, a), 1);
        for (int i = 0; i < 1000; i++) w.advance(0.7); // 700 m of half-second walking steps
        assertTrue(w.isFinished());
        assertEquals(0, GeoUtil.distance(0, 0, w.getLat(), w.getLng()), 0.01);
    }
}
