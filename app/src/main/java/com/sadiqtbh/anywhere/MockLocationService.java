package com.sadiqtbh.anywhere;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import androidx.core.app.NotificationCompat;

import java.util.Locale;

/** Keeps spoofing alive in the background and hosts the floating joystick. */
public class MockLocationService extends Service implements Engine.Listener {

    public static final String ACTION_STOP = "com.sadiqtbh.anywhere.STOP";
    public static final String ACTION_OVERLAY_SHOW = "com.sadiqtbh.anywhere.OVERLAY_SHOW";
    public static final String ACTION_OVERLAY_HIDE = "com.sadiqtbh.anywhere.OVERLAY_HIDE";
    private static final String CHANNEL = "anywhere_active";
    private static final int NID = 7;

    public static boolean overlayShowing = false;

    private View overlay;
    private WindowManager wm;
    private long lastNotif;

    @Override
    public void onCreate() {
        super.onCreate();
        Engine.get(this).addListener(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            hideOverlay();
            Engine.get(this).stop();
            stopSelf();
            return START_NOT_STICKY;
        }
        startInForeground();
        if (ACTION_OVERLAY_SHOW.equals(action)) showOverlay();
        else if (ACTION_OVERLAY_HIDE.equals(action)) hideOverlay();
        return START_NOT_STICKY;
    }

    private void startInForeground() {
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NID, n);
        }
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL,
                    getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Engine e = Engine.get(this);
        String text;
        if (e.state == Engine.ROUTE) {
            text = String.format(Locale.US, "%s • %s left",
                    e.paused ? getString(R.string.state_paused) : getString(R.string.state_moving),
                    GeoUtil.fmtDist(e.getRemaining()));
        } else if (e.state == Engine.JOYSTICK) {
            text = getString(R.string.state_joystick) + " • " + GeoUtil.fmtLatLng(e.lat, e.lng);
        } else {
            text = GeoUtil.fmtLatLng(e.lat, e.lng);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MockLocationService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_pin)
                .setColor(getColor(R.color.brand_primary))
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(0, getString(R.string.stop_restore), stop)
                .build();
    }

    @Override
    public void onEngineUpdate() {
        Engine e = Engine.get(this);
        if (!e.isActive()) return;
        long now = System.currentTimeMillis();
        if (now - lastNotif < 2000) return;
        lastNotif = now;
        try {
            getSystemService(NotificationManager.class).notify(NID, buildNotification());
        } catch (Exception ignored) { }
    }

    @Override
    public void onEngineError(String message) { }

    @SuppressLint({"ClickableViewAccessibility", "InflateParams"})
    private void showOverlay() {
        if (overlay != null) return;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        overlay = LayoutInflater.from(this).inflate(R.layout.overlay_joystick, null);
        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        float d = getResources().getDisplayMetrics().density;
        lp.x = (int) (16 * d);
        lp.y = (int) (260 * d);

        JoystickView joy = overlay.findViewById(R.id.overlayJoystick);
        joy.setOnMoveListener((x, y) -> {
            Engine e = Engine.get(this);
            if (e.state != Engine.JOYSTICK && e.hasPosition) e.startJoystick();
            e.setJoystick(x, y);
        });
        overlay.findViewById(R.id.overlayClose).setOnClickListener(v -> hideOverlay());
        View handle = overlay.findViewById(R.id.overlayHandle);
        handle.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy;
            float tx, ty;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                    sx = lp.x; sy = lp.y; tx = ev.getRawX(); ty = ev.getRawY();
                    return true;
                } else if (ev.getAction() == MotionEvent.ACTION_MOVE) {
                    lp.x = sx + (int) (ev.getRawX() - tx);
                    lp.y = sy + (int) (ev.getRawY() - ty);
                    wm.updateViewLayout(overlay, lp);
                    return true;
                }
                return false;
            }
        });
        wm.addView(overlay, lp);
        overlayShowing = true;
    }

    private void hideOverlay() {
        if (overlay != null && wm != null) {
            try { wm.removeView(overlay); } catch (Exception ignored) { }
        }
        overlay = null;
        overlayShowing = false;
        Engine.get(this).setJoystick(0, 0);
    }

    @Override
    public void onDestroy() {
        hideOverlay();
        Engine.get(this).removeListener(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
