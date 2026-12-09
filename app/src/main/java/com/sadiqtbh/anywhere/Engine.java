package com.sadiqtbh.anywhere;

import android.content.Context;
import android.content.Intent;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Core spoofing engine: owns the fake position and feeds it to Android's test location providers. */
public class Engine {

    public interface Listener {
        void onEngineUpdate();
        void onEngineError(String message);
    }

    public static final int IDLE = 0, HOLD = 1, ROUTE = 2, JOYSTICK = 3;
    private static final long TICK_MS = 500;

    private static Engine instance;

    public static synchronized Engine get(Context c) {
        if (instance == null) instance = new Engine(c.getApplicationContext());
        return instance;
    }

    private final Context app;
    private final LocationManager lm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final Random rnd = new Random();
    private final List<String> providers = new ArrayList<>();

    public double lat, lng;
    public boolean hasPosition;
    public int state = IDLE;
    public boolean paused;
    public double bearing;
    public double currentSpeed; // m/s

    public double speedKmh = 5;
    public boolean realistic = false;
    public int loops = 1;

    private double factor = 1;
    private long lastFactorMs;
    private RouteWalker walker;
    private float joyX, joyY;
    private boolean providersReady;
    private long lastTickMs;

    private Engine(Context c) {
        app = c;
        lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        providers.add(LocationManager.GPS_PROVIDER);
        providers.add(LocationManager.NETWORK_PROVIDER);
        if (Build.VERSION.SDK_INT >= 31) providers.add(LocationManager.FUSED_PROVIDER);
    }

    public void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public boolean isActive() { return state != IDLE; }

    public double getRemaining() { return walker != null ? walker.getRemaining() : 0; }
    public double getTotal() { return walker != null ? walker.getTotal() : 0; }

    public long cooldownEnd = 0;
    public double cooldownKm = 0;

    public static int cooldownMinutes(double km) {
        double[][] t = {{1,0},{5,2},{10,6},{25,11},{30,14},{65,22},{81,25},{100,35},{250,45},{500,60},{750,80},{1000,100},{1500,120}};
        if (km < 1) return 0;
        int m = 120;
        for (double[] r : t) { if (km <= r[0]) { m = (int) r[1]; break; } }
        return m;
    }

    public void teleport(double la, double lo) {
        if (hasPosition && state != IDLE) {
            double km = GeoUtil.distance(lat, lng, la, lo) / 1000.0;
            int min = cooldownMinutes(km);
            cooldownKm = km;
            cooldownEnd = min > 0 ? System.currentTimeMillis() + min * 60000L : 0;
        }
        lat = la;
        lng = lo;
        hasPosition = true;
        state = HOLD;
        paused = false;
        currentSpeed = 0;
        walker = null;
        begin();
    }

    public void startRoute(List<double[]> pts) {
        if (pts.size() < 2) return;
        walker = new RouteWalker(pts, loops);
        lat = walker.getLat();
        lng = walker.getLng();
        bearing = walker.getBearing();
        hasPosition = true;
        paused = false;
        state = ROUTE;
        begin();
    }

    public void setPaused(boolean p) {
        paused = p;
        notifyUpdate();
    }

    public void startJoystick() {
        if (!hasPosition) return;
        state = JOYSTICK;
        paused = false;
        walker = null;
        begin();
    }

    public void setJoystick(float x, float y) {
        joyX = x;
        joyY = y;
    }

    /** Stops spoofing and gives control back to the real GPS. */
    public void stop() {
        handler.removeCallbacks(tick);
        state = IDLE;
        paused = false;
        currentSpeed = 0;
        walker = null;
        hasPosition = false;
        removeProviders();
        app.stopService(new Intent(app, MockLocationService.class));
        notifyUpdate();
    }

    private void begin() {
        if (!ensureProviders()) return;
        try {
            ContextCompat.startForegroundService(app, new Intent(app, MockLocationService.class));
        } catch (Exception e) {
            // Service could not start (e.g. app in background); ticking still works while app is visible.
        }
        lastTickMs = SystemClock.elapsedRealtime();
        handler.removeCallbacks(tick);
        handler.post(tick);
        notifyUpdate();
    }

    @SuppressWarnings("deprecation")
    private boolean ensureProviders() {
        if (providersReady) return true;
        boolean any = false;
        for (String p : providers) {
            try {
                try { lm.removeTestProvider(p); } catch (Exception ignored) { }
                lm.addTestProvider(p, false, false, false, false, true, true, true,
                        Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
                lm.setTestProviderEnabled(p, true);
                any = true;
            } catch (SecurityException se) {
                fail(app.getString(R.string.err_not_mock_app));
                return false;
            } catch (Exception ignored) {
                // Some providers (e.g. fused on a few ROMs) can't be mocked; GPS + network are enough.
            }
        }
        if (!any) {
            fail(app.getString(R.string.err_not_mock_app));
            return false;
        }
        providersReady = true;
        return true;
    }

    private void removeProviders() {
        for (String p : providers) {
            try { lm.setTestProviderEnabled(p, false); } catch (Exception ignored) { }
            try { lm.removeTestProvider(p); } catch (Exception ignored) { }
        }
        providersReady = false;
    }

    private void fail(String msg) {
        handler.removeCallbacks(tick);
        state = IDLE;
        providersReady = false;
        for (Listener l : new ArrayList<>(listeners)) l.onEngineError(msg);
        notifyUpdate();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.elapsedRealtime();
            double dt = Math.min(2.0, (now - lastTickMs) / 1000.0);
            lastTickMs = now;
            step(dt, now);
            if (!push()) return;
            notifyUpdate();
            if (state != IDLE) handler.postDelayed(this, TICK_MS);
        }
    };

    private void step(double dt, long now) {
        if (realistic) {
            if (now - lastFactorMs > 5000) {
                factor = 0.7 + rnd.nextDouble() * 0.6; // +/-30%
                lastFactorMs = now;
            }
        } else {
            factor = 1;
        }
        double speed = speedKmh / 3.6 * factor;

        if (state == ROUTE && walker != null) {
            if (paused) {
                currentSpeed = 0;
                return;
            }
            walker.advance(speed * dt);
            lat = walker.getLat();
            lng = walker.getLng();
            bearing = walker.getBearing();
            currentSpeed = speed;
            if (walker.isFinished()) {
                state = HOLD;
                currentSpeed = 0;
            }
        } else if (state == JOYSTICK) {
            double mag = Math.min(1, Math.hypot(joyX, joyY));
            if (mag > 0.08) {
                bearing = (Math.toDegrees(Math.atan2(joyX, -joyY)) + 360) % 360;
                double[] p = GeoUtil.destination(lat, lng, bearing, speed * mag * dt);
                lat = p[0];
                lng = p[1];
                currentSpeed = speed * mag;
            } else {
                currentSpeed = 0;
            }
        } else {
            currentSpeed = 0;
        }
    }

    private boolean push() {
        for (String p : providers) {
            Location l = new Location(p);
            l.setLatitude(lat);
            l.setLongitude(lng);
            l.setAltitude(12);
            l.setAccuracy(LocationManager.NETWORK_PROVIDER.equals(p) ? 10f : 3.5f);
            l.setTime(System.currentTimeMillis());
            l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            l.setSpeed((float) currentSpeed);
            l.setBearing((float) bearing);
            if (Build.VERSION.SDK_INT >= 26) {
                l.setBearingAccuracyDegrees(5f);
                l.setSpeedAccuracyMetersPerSecond(0.5f);
                l.setVerticalAccuracyMeters(3f);
            }
            try {
                lm.setTestProviderLocation(p, l);
            } catch (SecurityException se) {
                fail(app.getString(R.string.err_not_mock_app));
                return false;
            } catch (Exception ignored) {
                // provider not registered (e.g. fused unsupported) - skip
            }
        }
        return true;
    }

    private void notifyUpdate() {
        for (Listener l : new ArrayList<>(listeners)) l.onEngineUpdate();
    }
}
