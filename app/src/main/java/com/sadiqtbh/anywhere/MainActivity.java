package com.sadiqtbh.anywhere;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements Engine.Listener {

    static final int M_TELEPORT = 0, M_JUMP = 1, M_TWO = 2, M_MULTI = 3, M_JOY = 4;

    private MapView map;
    private Engine engine;
    private int mode = M_TELEPORT;
    private final List<double[]> pts = new ArrayList<>();
    private int jumpIndex = -1;
    private boolean follow = true;
    private boolean setupShown = false;

    private Marker currentMarker;
    private Polyline routeLine;
    private final List<Marker> pointMarkers = new ArrayList<>();

    private TextView tvStatus, tvHint, tvSpeed, tvLoops;
    private View statusDot, speedPanel, loopsRow, joyPanel;
    private SeekBar seekSpeed;
    private CompoundButton cbRealistic;
    private EditText etSearch;
    private MaterialButton btnPrimary, btnSecondary, btnStop, btnClear, btnFloat;
    private TextView[] tabs;
    private TextView tvTitle, tvSub, tvCoords, tvChip, tvSpeedLabel;
    private View chipDot, coordsRow;
    private String placeTitle, placeSub;

    private ActivityResultLauncher<String[]> permLauncher;
    private ActivityResultLauncher<String[]> gpxOpen;
    private ActivityResultLauncher<String> gpxCreate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue("PlaceShift/1.0 (Android; www.sadiqtbh.dev)");
        Configuration.getInstance().setOsmdroidBasePath(new File(getFilesDir(), "osmdroid"));
        Configuration.getInstance().setOsmdroidTileCache(new File(getCacheDir(), "tiles"));

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);
        engine = Engine.get(this);

        View ui = findViewById(R.id.ui);
        ViewCompat.setOnApplyWindowInsetsListener(ui, (v, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(b.left, b.top, b.right, b.bottom);
            return insets;
        });

        bindViews();
        setupMap();
        setupControls();
        setupLaunchers();

        if (engine.hasPosition) {
            map.getController().setZoom(16.0);
            map.getController().setCenter(new GeoPoint(engine.lat, engine.lng));
        } else {
            centerOnRealLocation();
        }
        selectMode(M_TELEPORT);
        requestPermissionsIfNeeded();
    }

    private void bindViews() {
        map = findViewById(R.id.map);
        tvStatus = findViewById(R.id.tvStatus);
        tvHint = findViewById(R.id.tvHint);
        tvSpeed = findViewById(R.id.tvSpeed);
        tvLoops = findViewById(R.id.tvLoops);
        statusDot = findViewById(R.id.statusDot);
        speedPanel = findViewById(R.id.speedPanel);
        loopsRow = findViewById(R.id.loopsRow);
        joyPanel = findViewById(R.id.joyPanel);
        seekSpeed = findViewById(R.id.seekSpeed);
        cbRealistic = findViewById(R.id.cbRealistic);
        etSearch = findViewById(R.id.etSearch);
        btnPrimary = findViewById(R.id.btnPrimary);
        btnSecondary = findViewById(R.id.btnSecondary);
        btnStop = findViewById(R.id.btnStop);
        btnClear = findViewById(R.id.btnClear);
        btnFloat = findViewById(R.id.btnFloat);
        tabs = new TextView[]{findViewById(R.id.tabTeleport), findViewById(R.id.tabJump), findViewById(R.id.tabTwo),
                findViewById(R.id.tabMulti), findViewById(R.id.tabJoy)};
        tvTitle = findViewById(R.id.tvTitle);
        tvSub = findViewById(R.id.tvSub);
        tvCoords = findViewById(R.id.tvCoords);
        coordsRow = (View) tvCoords.getParent();
        tvChip = findViewById(R.id.tvChip);
        chipDot = findViewById(R.id.chipDot);
        tvSpeedLabel = findViewById(R.id.tvSpeedLabel);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupMap() {
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.setTilesScaledToDpi(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.setMinZoomLevel(3.0);
        map.setMaxZoomLevel(19.5);
        map.setHorizontalMapRepetitionEnabled(true);
        map.setVerticalMapRepetitionEnabled(false);
        map.getOverlays().add(0, new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                onMapTap(p.getLatitude(), p.getLongitude());
                return true;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) { return false; }
        }));
        map.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_MOVE) follow = false;
            return false;
        });
        currentMarker = new Marker(map);
        currentMarker.setIcon(makeDot());
        currentMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        currentMarker.setInfoWindow(null);
        currentMarker.setOnMarkerClickListener((m, mv) -> true);
    }

    private void setupControls() {
        for (int k = 0; k < tabs.length; k++) {
            final int m = k;
            tabs[k].setOnClickListener(v -> { if (mode != m) selectMode(m); });
        }
        findViewById(R.id.btnQuickFav).setOnClickListener(v -> saveFavorite());

        seekSpeed.setProgress((int) Math.round(engine.speedKmh) - 1);
        tvSpeed.setText(String.format(Locale.US, "%d km/h", Math.round(engine.speedKmh)));
        tvSpeedLabel.setText(speedLabel((int) Math.round(engine.speedKmh)));
        seekSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                engine.speedKmh = p + 1;
                tvSpeed.setText(String.format(Locale.US, "%d km/h", p + 1));
                tvSpeedLabel.setText(speedLabel(p + 1));
                updateHint();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        cbRealistic.setChecked(engine.realistic);
        cbRealistic.setOnCheckedChangeListener((b, c) -> engine.realistic = c);

        tvLoops.setText(String.valueOf(engine.loops));
        findViewById(R.id.btnLoopMinus).setOnClickListener(v -> {
            engine.loops = Math.max(1, engine.loops - 1);
            tvLoops.setText(String.valueOf(engine.loops));
            updateHint();
        });
        findViewById(R.id.btnLoopPlus).setOnClickListener(v -> {
            engine.loops = Math.min(99, engine.loops + 1);
            tvLoops.setText(String.valueOf(engine.loops));
            updateHint();
        });

        JoystickView joy = findViewById(R.id.joystick);
        joy.setOnMoveListener((x, y) -> {
            if (engine.state != Engine.JOYSTICK) {
                if (engine.hasPosition && engine.isActive()) engine.startJoystick();
                else return;
            }
            engine.setJoystick(x, y);
            follow = true;
        });
        btnFloat.setOnClickListener(v -> toggleFloatingJoystick());

        btnPrimary.setOnClickListener(v -> onPrimary());
        btnSecondary.setOnClickListener(v -> onSecondary());
        btnStop.setOnClickListener(v -> {
            engine.stop();
            jumpIndex = -1;
            Toast.makeText(this, "Real GPS restored", Toast.LENGTH_SHORT).show();
        });
        btnClear.setOnClickListener(v -> {
            pts.clear();
            jumpIndex = -1;
            redraw();
        });

        findViewById(R.id.btnSearch).setOnClickListener(v -> doSearch());
        etSearch.setOnClickListener(v -> etSearch.selectAll());
        etSearch.setOnEditorActionListener((v, actionId, ev) -> {
            if (ev != null && ev.getAction() == android.view.KeyEvent.ACTION_UP) return true;
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch();
                return true;
            }
            return false;
        });
        findViewById(R.id.btnMenu).setOnClickListener(this::showMenu);
        findViewById(R.id.fabMyLoc).setOnClickListener(v -> {
            follow = true;
            if (engine.hasPosition) {
                map.getController().animateTo(new GeoPoint(engine.lat, engine.lng), Math.max(map.getZoomLevelDouble(), 15.0), 600L);
            } else {
                centerOnRealLocation();
            }
        });
        findViewById(R.id.fabFav).setOnClickListener(v -> showSaved(Store.FAVORITES));
        findViewById(R.id.fabHistory).setOnClickListener(v -> showSaved(Store.HISTORY));
    }

    private void setupLaunchers() {
        permLauncher = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> {
            if (hasLocationPermission() && !engine.hasPosition) centerOnRealLocation();
            checkSetup(false);
        });
        gpxOpen = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri == null) return;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                List<double[]> list = GpxUtil.parse(in);
                if (list.size() < 2) {
                    Toast.makeText(this, "No route points found in this GPX file", Toast.LENGTH_LONG).show();
                    return;
                }
                selectMode(M_MULTI);
                pts.clear();
                pts.addAll(list);
                redraw();
                zoomToPoints(list);
                Toast.makeText(this, "Imported " + list.size() + " points", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Could not read GPX: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
        gpxCreate = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/gpx+xml"), uri -> {
            if (uri == null) return;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                out.write(GpxUtil.write("PlaceShift route", exportPoints()).getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "GPX exported", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    // ---------------------------------------------------------------- modes

    private String speedLabel(int kmh) {
        return kmh <= 8 ? "Walking" : kmh <= 25 ? "Cycling" : "Driving";
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private void selectMode(int m) {
        for (int k = 0; k < tabs.length; k++) tabs[k].setSelected(k == m);
        setMode(m);
    }

    private void setMode(int m) {
        if (mode != m) {
            pts.clear();
            jumpIndex = -1;
        }
        mode = m;
        speedPanel.setVisibility(m == M_TWO || m == M_MULTI || m == M_JOY ? View.VISIBLE : View.GONE);
        loopsRow.setVisibility(m == M_TWO || m == M_MULTI ? View.VISIBLE : View.GONE);
        joyPanel.setVisibility(m == M_JOY ? View.VISIBLE : View.GONE);
        redraw();
    }

    private void onMapTap(double lat, double lng) {
        double[] p = {lat, lng};
        placeTitle = null;
        placeSub = null;
        switch (mode) {
            case M_TELEPORT:
            case M_JOY:
                pts.clear();
                pts.add(p);
                break;
            case M_TWO:
                if (engine.hasPosition) {
                    pts.clear();
                    pts.add(p);
                } else {
                    if (pts.size() >= 2) pts.remove(1);
                    pts.add(p);
                }
                break;
            case M_JUMP:
            case M_MULTI:
                pts.add(p);
                break;
        }
        redraw();
    }

    private List<double[]> routeFor() {
        List<double[]> list = new ArrayList<>();
        if (engine.hasPosition) list.add(new double[]{engine.lat, engine.lng});
        list.addAll(pts);
        return list;
    }

    private void onPrimary() {
        switch (mode) {
            case M_TELEPORT: {
                if (pts.isEmpty()) { toast("Tap the map or search to choose a place first"); return; }
                if (!ensureReady()) return;
                double[] p = pts.get(0);
                engine.teleport(p[0], p[1]);
                Store.add(this, Store.HISTORY, Store.make(GeoUtil.fmtLatLng(p[0], p[1]), pts));
                follow = true;
                map.getController().animateTo(new GeoPoint(p[0], p[1]), Math.max(map.getZoomLevelDouble(), 15.0), 600L);
                pts.clear();
                redraw();
                toast("Location changed");
                break;
            }
            case M_JUMP: {
                if (pts.isEmpty()) { toast("Tap the map to add jump points first"); return; }
                if (jumpIndex >= pts.size() - 1) { toast("This is the last point"); return; }
                if (!ensureReady()) return;
                jumpIndex = jumpIndex < 0 ? 0 : jumpIndex + 1;
                if (jumpIndex == 0) Store.add(this, Store.HISTORY, Store.make("Jump route (" + pts.size() + " points)", pts));
                jumpTo(jumpIndex);
                break;
            }
            case M_TWO:
            case M_MULTI: {
                if (engine.state == Engine.ROUTE) {
                    engine.setPaused(!engine.paused);
                    return;
                }
                List<double[]> list = routeFor();
                if (list.size() < 2) {
                    toast(mode == M_TWO ? "Tap your destination on the map" : "Tap at least one stop on the map");
                    return;
                }
                if (!ensureReady()) return;
                engine.startRoute(list);
                Store.add(this, Store.HISTORY, Store.make((mode == M_TWO ? "Two-spot route" : "Multi-spot route (" + pts.size() + " stops)"), pts.size() > 1 ? pts : list));
                follow = true;
                break;
            }
            case M_JOY: {
                if (!engine.hasPosition) {
                    if (pts.isEmpty()) { toast("Tap the map to set where the joystick starts"); return; }
                    if (!ensureReady()) return;
                    engine.teleport(pts.get(0)[0], pts.get(0)[1]);
                } else if (!ensureReady()) return;
                engine.startJoystick();
                pts.clear();
                follow = true;
                redraw();
                break;
            }
        }
    }

    private void onSecondary() {
        if (mode == M_JUMP && jumpIndex > 0) {
            jumpIndex--;
            jumpTo(jumpIndex);
        }
    }

    private void jumpTo(int i) {
        double[] p = pts.get(i);
        engine.teleport(p[0], p[1]);
        follow = true;
        map.getController().animateTo(new GeoPoint(p[0], p[1]), Math.max(map.getZoomLevelDouble(), 15.0), 500L);
        redraw();
    }

    private boolean ensureReady() {
        if (!hasLocationPermission()) {
            requestPermissionsIfNeeded();
            toast("Allow location permission first");
            return false;
        }
        if (!isMockAppSelected()) {
            checkSetup(true);
            return false;
        }
        return true;
    }

    private void toggleFloatingJoystick() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Allow display over other apps")
                    .setMessage("The floating joystick needs permission to appear over other apps. Turn on \"Allow display over other apps\" for PlaceShift, then come back.")
                    .setPositiveButton("Open settings", (d, w) -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
                        }
                    })
                    .setNegativeButton(R.string.later, null)
                    .show();
            return;
        }
        if (MockLocationService.overlayShowing) {
            startService(new Intent(this, MockLocationService.class).setAction(MockLocationService.ACTION_OVERLAY_HIDE));
            btnFloat.setText(R.string.float_joystick);
            return;
        }
        if (engine.state != Engine.JOYSTICK) {
            onPrimary();
            if (engine.state != Engine.JOYSTICK) return;
        }
        ContextCompat.startForegroundService(this,
                new Intent(this, MockLocationService.class).setAction(MockLocationService.ACTION_OVERLAY_SHOW));
        btnFloat.setText("Hide floating joystick");
        toast("Floating joystick is on. Switch to any app and walk.");
    }

    // ---------------------------------------------------------------- drawing

    private void redraw() {
        for (Marker m : pointMarkers) map.getOverlays().remove(m);
        pointMarkers.clear();
        if (routeLine != null) {
            map.getOverlays().remove(routeLine);
            routeLine = null;
        }
        int primary = getColor(R.color.brand_primary);
        int accent = getColor(R.color.brand_accent);

        if ((mode == M_TWO || mode == M_MULTI || mode == M_JUMP) && !pts.isEmpty()) {
            List<double[]> line = mode == M_JUMP ? new ArrayList<>(pts) : routeFor();
            if (engine.state == Engine.ROUTE) line = new ArrayList<>(pts);
            if (line.size() >= 2) {
                routeLine = new Polyline(map);
                List<GeoPoint> gp = new ArrayList<>();
                for (double[] p : line) gp.add(new GeoPoint(p[0], p[1]));
                routeLine.setPoints(gp);
                Paint paint = routeLine.getOutlinePaint();
                paint.setColor(mode == M_JUMP ? 0x993355FF : primary);
                paint.setStrokeWidth(6 * getResources().getDisplayMetrics().density);
                paint.setStrokeCap(Paint.Cap.ROUND);
                if (mode == M_JUMP) paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{18, 14}, 0));
                routeLine.setInfoWindow(null);
                map.getOverlays().add(routeLine);
            }
        }
        for (int i = 0; i < pts.size(); i++) {
            double[] p = pts.get(i);
            Marker m = new Marker(map);
            m.setPosition(new GeoPoint(p[0], p[1]));
            String label = (mode == M_TELEPORT || mode == M_JOY || (mode == M_TWO && pts.size() == 1)) ? "" : String.valueOf(i + 1);
            boolean active = mode == M_JUMP && i == jumpIndex;
            m.setIcon(makePin(label, active ? accent : primary));
            m.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            m.setInfoWindow(null);
            final int idx = i;
            m.setOnMarkerClickListener((mk, mv) -> {
                if (idx < pts.size()) pts.remove(idx);
                if (jumpIndex >= pts.size()) jumpIndex = pts.size() - 1;
                redraw();
                return true;
            });
            pointMarkers.add(m);
            map.getOverlays().add(m);
        }
        // keep the current-location dot on top
        map.getOverlays().remove(currentMarker);
        if (engine.hasPosition && engine.isActive()) {
            currentMarker.setPosition(new GeoPoint(engine.lat, engine.lng));
            map.getOverlays().add(currentMarker);
        }
        map.invalidate();
        updateHint();
        updateButtons();
    }

    private void updateHint() {
        String h;
        switch (mode) {
            case M_TELEPORT:
                if (pts.isEmpty()) h = "Tap the map or search for a place, then press Move.";
                else {
                    double[] p = pts.get(0);
                    h = engine.hasPosition ? GeoUtil.fmtDist(GeoUtil.distance(engine.lat, engine.lng, p[0], p[1])) + " away" : "";
                }
                break;
            case M_JUMP:
                if (pts.isEmpty()) h = "Tap the map to add jump points. Press Start, then Next / Prev to hop between them.";
                else if (jumpIndex < 0) h = pts.size() + " jump point(s). Tap a pin to remove it.";
                else h = "At point " + (jumpIndex + 1) + " of " + pts.size() + ".";
                break;
            case M_TWO:
            case M_MULTI: {
                List<double[]> list = routeFor();
                if (engine.state == Engine.ROUTE) {
                    h = GeoUtil.fmtDist(engine.getRemaining()) + " left of " + GeoUtil.fmtDist(engine.getTotal())
                            + " · about " + GeoUtil.fmtTime(engine.getRemaining() / (engine.speedKmh / 3.6));
                } else if (list.size() < 2) {
                    if (mode == M_TWO) h = engine.hasPosition ? "Tap your destination on the map." : "Tap a start point, then a destination.";
                    else h = engine.hasPosition ? "Tap stops on the map in order. The route starts from your current spoofed location."
                            : "Tap stops on the map in order (at least 2).";
                } else {
                    double d = GeoUtil.pathLength(list) * engine.loops;
                    h = (mode == M_MULTI ? pts.size() + " stops · " : "") + GeoUtil.fmtDist(d)
                            + " · about " + GeoUtil.fmtTime(d / (engine.speedKmh / 3.6)) + " at " + Math.round(engine.speedKmh) + " km/h";
                }
                break;
            }
            default:
                if (engine.state == Engine.JOYSTICK) h = "Drag the joystick to walk. Turn on the floating joystick to control it over other apps.";
                else if (engine.hasPosition) h = "Press Start to walk from your current spoofed location.";
                else h = pts.isEmpty() ? "Tap the map to choose where to start, then press Start." : "Start point selected. Press Start.";
        }
        updateInfo(h);
    }

    private void updateInfo(String h) {
        boolean tp = mode == M_TELEPORT;
        String title, sub, coords = null;
        if (tp) {
            boolean act = engine.hasPosition && engine.isActive();
            if (!pts.isEmpty()) {
                double[] p = pts.get(0);
                title = placeTitle != null ? placeTitle : "Dropped pin";
                sub = placeSub != null ? placeSub : "Selected on the map";
                coords = GeoUtil.fmtLatLng(p[0], p[1]);
            } else if (act) {
                title = placeTitle != null ? placeTitle : "Current location";
                sub = placeSub != null ? placeSub : "Your virtual location";
                coords = GeoUtil.fmtLatLng(engine.lat, engine.lng);
            } else {
                title = "Choose a location";
                sub = "Search or tap the map";
            }
            String hh = pts.isEmpty() ? "" : h;
            tvHint.setText(hh);
            tvHint.setVisibility(hh.isEmpty() ? View.GONE : View.VISIBLE);
        } else {
            title = mode == M_JUMP ? "Jump teleport" : mode == M_TWO ? "Two-spot route"
                    : mode == M_MULTI ? "Your route" : "Explore freely";
            if (engine.state == Engine.ROUTE) title = engine.paused ? "Route paused" : "Moving along route";
            sub = h;
            tvHint.setText("");
            tvHint.setVisibility(View.GONE);
        }
        tvTitle.setText(title);
        tvSub.setText(sub);
        tvSub.setMaxLines(2);
        coordsRow.setVisibility(coords == null ? View.GONE : View.VISIBLE);
        if (coords != null) tvCoords.setText(coords);
    }

    private void updateButtons() {
        btnClear.setVisibility(pts.isEmpty() ? View.GONE : View.VISIBLE);
        btnStop.setVisibility(engine.isActive() ? View.VISIBLE : View.GONE);
        btnSecondary.setVisibility(mode == M_JUMP && jumpIndex > 0 ? View.VISIBLE : View.GONE);
        btnSecondary.setText("◀ Prev");
        btnPrimary.setEnabled(true);
        switch (mode) {
            case M_TELEPORT: btnPrimary.setText(engine.isActive() ? "Move again" : "Move here"); break;
            case M_JUMP: btnPrimary.setText(jumpIndex < 0 ? "Start" : "Next ▶"); break;
            case M_TWO:
            case M_MULTI:
                if (engine.state == Engine.ROUTE) btnPrimary.setText(engine.paused ? "Resume" : "Pause");
                else btnPrimary.setText("Start");
                break;
            default:
                if (engine.state == Engine.JOYSTICK) {
                    btnPrimary.setText("Walking");
                    btnPrimary.setEnabled(false);
                } else btnPrimary.setText("Start");
        }
        btnFloat.setText(MockLocationService.overlayShowing ? "Hide floating joystick" : getString(R.string.float_joystick));
    }

    private final Runnable cooldownTick = this::updateStatus;

    private void updateStatus() {
        int color;
        String s, chip;
        switch (engine.state) {
            case Engine.HOLD:
                s = "Your virtual location is set";
                chip = "Location active";
                color = getColor(R.color.brand_accent);
                break;
            case Engine.ROUTE:
                s = engine.paused ? "Paused" : String.format(Locale.US, "Moving · %.1f km/h", engine.currentSpeed * 3.6);
                chip = engine.paused ? "Route paused" : "Route active";
                color = getColor(R.color.brand_primary);
                break;
            case Engine.JOYSTICK:
                s = String.format(Locale.US, "Joystick · %.1f km/h", engine.currentSpeed * 3.6);
                chip = "Joystick active";
                color = getColor(R.color.brand_primary);
                break;
            default:
                s = "Ready to change location";
                chip = "Real GPS";
                color = 0xFF9AA2B8;
        }
        long left = engine.cooldownEnd - System.currentTimeMillis();
        if (engine.isActive() && left > 0) {
            s += String.format(Locale.US, "  |  Cooldown %d:%02d", left / 60000, (left / 1000) % 60);
        }
        tvStatus.setText(s);
        tvStatus.removeCallbacks(cooldownTick);
        if (left > 0) tvStatus.postDelayed(cooldownTick, 1000);
        statusDot.setBackgroundTintList(ColorStateList.valueOf(color));
        chipDot.setBackgroundTintList(ColorStateList.valueOf(color));
        tvChip.setText(chip);
        updateInfo2();
    }

    private void updateInfo2() { if (tvTitle != null) updateHint(); }

    private int lastState = -1;
    private boolean lastPaused;

    @Override
    public void onEngineUpdate() {
        updateStatus();
        if (engine.hasPosition && engine.isActive()) {
            GeoPoint gp = new GeoPoint(engine.lat, engine.lng);
            currentMarker.setPosition(gp);
            if (!map.getOverlays().contains(currentMarker)) map.getOverlays().add(currentMarker);
            if (follow && (engine.state == Engine.ROUTE || engine.state == Engine.JOYSTICK)) map.getController().setCenter(gp);
            map.invalidate();
        } else if (map.getOverlays().remove(currentMarker)) {
            map.invalidate();
        }
        if (lastState != engine.state || lastPaused != engine.paused) {
            if (lastState == Engine.ROUTE && engine.state == Engine.HOLD) { toast("Route finished"); pts.clear(); }
            lastState = engine.state;
            lastPaused = engine.paused;
            redraw();
        } else if (engine.state == Engine.ROUTE) {
            updateHint();
        }
    }

    @Override
    public void onEngineError(String message) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Can't change location yet")
                .setMessage(message)
                .setPositiveButton(R.string.open_dev_options, (d, w) -> openDevOptions())
                .setNegativeButton(R.string.later, null)
                .show();
    }

    // ---------------------------------------------------------------- setup + permissions

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermissionsIfNeeded() {
        List<String> need = new ArrayList<>();
        if (!hasLocationPermission()) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!need.isEmpty()) permLauncher.launch(need.toArray(new String[0]));
        else checkSetup(false);
    }

    @SuppressWarnings("deprecation")
    private boolean isMockAppSelected() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            int m = ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), getPackageName());
            return m == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    private void checkSetup(boolean force) {
        if (isMockAppSelected()) return;
        if (!force && setupShown) return;
        setupShown = true;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.setup_title)
                .setMessage(R.string.setup_body)
                .setPositiveButton(R.string.open_dev_options, (d, w) -> openDevOptions())
                .setNeutralButton(R.string.open_about_phone, (d, w) -> {
                    try { startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                })
                .setNegativeButton(R.string.later, null)
                .show();
    }

    private void openDevOptions() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)); }
            catch (Exception ignored) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }
    }

    @SuppressLint("MissingPermission")
    private void centerOnRealLocation() {
        Location best = null;
        if (hasLocationPermission()) {
            LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
            for (String p : lm.getProviders(true)) {
                try {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
                } catch (Exception ignored) { }
            }
        }
        if (best != null) {
            map.getController().setZoom(15.0);
            map.getController().animateTo(new GeoPoint(best.getLatitude(), best.getLongitude()));
        } else if (map.getZoomLevelDouble() < 3.5) {
            map.getController().setZoom(3.5);
            map.getController().setCenter(new GeoPoint(25.0, 30.0));
        }
    }

    // ---------------------------------------------------------------- search

    private void doSearch() {
        String q = etSearch.getText().toString().trim();
        hideKeyboard();
        if (q.isEmpty()) return;
        double[] ll = GeoUtil.parseLatLng(q);
        if (ll != null) {
            showPlace(ll[0], ll[1]);
            return;
        }
        toast("Searching…");
        new Thread(() -> {
            try {
                URL url = new URL("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&q="
                        + URLEncoder.encode(q, "UTF-8"));
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setRequestProperty("User-Agent", "PlaceShift/1.0 (Android; www.sadiqtbh.dev)");
                c.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag());
                c.setConnectTimeout(10000);
                c.setReadTimeout(15000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                JSONArray arr = new JSONArray(sb.toString());
                List<String> names = new ArrayList<>();
                List<double[]> coords = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    names.add(o.optString("display_name"));
                    coords.add(new double[]{o.getDouble("lat"), o.getDouble("lon")});
                }
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (names.isEmpty()) { toast("No places found"); return; }
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("Choose a place")
                            .setItems(names.toArray(new String[0]), (d, w) -> showPlace(coords.get(w)[0], coords.get(w)[1], names.get(w)))
                            .setNegativeButton("Cancel", null)
                            .show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Search failed. Check your internet connection."));
            }
        }).start();
    }

    private void showPlace(double lat, double lng) { showPlace(lat, lng, null); }

    private void showPlace(double lat, double lng, String fullName) {
        follow = false;
        map.getController().setZoom(16.0);
        map.getController().animateTo(new GeoPoint(lat, lng));
        onMapTap(lat, lng);
        if (fullName != null && !fullName.isEmpty()) {
            String[] parts = fullName.split(",\\s*");
            placeTitle = parts[0];
            placeSub = parts.length > 2 ? parts[parts.length - 2] + ", " + parts[parts.length - 1]
                    : parts.length == 2 ? parts[1] : null;
            updateHint();
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(etSearch.getWindowToken(), 0);
        etSearch.clearFocus();
    }

    // ---------------------------------------------------------------- menu, favorites, history, GPX

    private View menuRow(int icon, String text, boolean danger, Runnable r, PopupWindow[] pw) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), 0, dp(18), 0);
        row.setMinimumHeight(dp(52));
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(danger ? 0xFFE5484D : 0xFF121A33);
        row.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setTextColor(danger ? 0xFFE5484D : 0xFF121A33);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(dp(16));
        row.addView(t, lp);
        row.setOnClickListener(v -> {
            if (pw[0] != null) pw[0].dismiss();
            r.run();
        });
        return row;
    }

    private View menuDivider() {
        View v = new View(this);
        v.setBackgroundColor(0xFFEEF0F6);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(dp(18), dp(4), dp(18), dp(4));
        v.setLayoutParams(lp);
        return v;
    }

    private void showMenu(View anchor) {
        final PopupWindow[] pw = new PopupWindow[1];
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_menu);
        box.setPadding(0, dp(8), 0, dp(8));
        box.addView(menuRow(R.drawable.ic_m_star, "Save to favorites", false, this::saveFavorite, pw));
        box.addView(menuDivider());
        box.addView(menuRow(R.drawable.ic_m_import, "Import GPX route", false, () -> gpxOpen.launch(new String[]{"*/*"}), pw));
        box.addView(menuRow(R.drawable.ic_m_export, "Export route as GPX", false, () -> {
            if (exportPoints().isEmpty()) toast("Add some points or start a route first");
            else gpxCreate.launch("placeshift-route.gpx");
        }, pw));
        box.addView(menuDivider());
        box.addView(menuRow(R.drawable.ic_m_help, "Setup guide", false, this::checkSetupInfo, pw));
        box.addView(menuRow(R.drawable.ic_m_info, "About PlaceShift", false, this::showAbout, pw));
        box.addView(menuDivider());
        box.addView(menuRow(R.drawable.ic_m_pin, "Stop & restore real GPS", true, () -> {
            engine.stop();
            toast("Real GPS restored");
        }, pw));
        int w = dp(270);
        pw[0] = new PopupWindow(box, w, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pw[0].setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pw[0].setElevation(dp(12));
        pw[0].showAsDropDown(anchor, anchor.getWidth() - w, -dp(6));
    }

    private void styleSheet(BottomSheetDialog d) {
        d.setOnShowListener(x -> {
            View b = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (b != null) {
                b.setBackgroundResource(R.drawable.bg_sheet);
                BottomSheetBehavior<View> bh = BottomSheetBehavior.from(b);
                bh.setState(BottomSheetBehavior.STATE_EXPANDED);
                bh.setSkipCollapsed(true);
            }
        });
    }

    private void showAbout() {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.sheet_about, null);
        String ver = "1.0.0";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        ((TextView) v.findViewById(R.id.tvVersion)).setText("Version " + ver);
        LinearLayout rows = v.findViewById(R.id.aboutRows);
        int[] ic = {R.drawable.ic_m_person, R.drawable.ic_m_block, R.drawable.ic_m_phone};
        String[] tx = {"No account required", "No ads or subscriptions", "Everything stays on your phone"};
        for (int k = 0; k < 3; k++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(44));
            ImageView iv = new ImageView(this);
            iv.setImageResource(ic[k]);
            iv.setColorFilter(0xFF121A33);
            row.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView t = new TextView(this);
            t.setText(tx[k]);
            t.setTextSize(16);
            t.setTextColor(0xFF121A33);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(dp(18));
            row.addView(t, lp);
            rows.addView(row);
        }
        v.findViewById(R.id.btnDone).setOnClickListener(x -> d.dismiss());
        d.setContentView(v);
        styleSheet(d);
        d.show();
    }

    private void checkSetupInfo() {
        if (isMockAppSelected()) {
            new MaterialAlertDialogBuilder(this).setTitle("You're all set")
                    .setMessage("PlaceShift is selected as the mock location app. Pick a mode, choose a place and press Move or Start.")
                    .setPositiveButton("OK", null).show();
        } else checkSetup(true);
    }

    private List<double[]> exportPoints() {
        if (pts.size() >= 2) return new ArrayList<>(pts);
        List<double[]> l = routeFor();
        return l;
    }

    private void saveFavorite() {
        final List<double[]> toSave = new ArrayList<>();
        if (!pts.isEmpty()) toSave.addAll(pts);
        else if (engine.hasPosition) toSave.add(new double[]{engine.lat, engine.lng});
        if (toSave.isEmpty()) { toast("Select a place or route first"); return; }
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint(toSave.size() > 1 ? "Route name" : "Place name");
        if (toSave.size() == 1 && placeTitle != null) input.setText(placeTitle);
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        new MaterialAlertDialogBuilder(this)
                .setTitle(toSave.size() > 1 ? "Save route" : "Save place")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = toSave.size() > 1 ? "Route (" + toSave.size() + " points)"
                            : GeoUtil.fmtLatLng(toSave.get(0)[0], toSave.get(0)[1]);
                    Store.add(this, Store.FAVORITES, Store.make(name, toSave));
                    toast("Saved to favorites");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSaved(String key) {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.sheet_saved, null);
        final String[] cur = {key};
        final Runnable[] render = new Runnable[1];
        TextView tabFav = v.findViewById(R.id.tabFav);
        TextView tabRec = v.findViewById(R.id.tabRecent);
        TextView action = v.findViewById(R.id.btnSheetAction);
        LinearLayout box = v.findViewById(R.id.listBox);
        render[0] = () -> {
            boolean fav = Store.FAVORITES.equals(cur[0]);
            tabFav.setSelected(fav);
            tabRec.setSelected(!fav);
            box.removeAllViews();
            List<Store.Item> items = Store.load(this, cur[0]);
            if (items.isEmpty()) {
                TextView e = new TextView(this);
                e.setText(fav ? "No favorites yet. Save a place to see it here." : "No recent places yet.");
                e.setTextColor(0xFF5B6480);
                e.setTextSize(15);
                e.setPadding(0, dp(28), 0, dp(28));
                box.addView(e);
            }
            for (int i2 = 0; i2 < items.size(); i2++) {
                final int idx = i2;
                final Store.Item it = items.get(i2);
                View row = getLayoutInflater().inflate(R.layout.item_saved, box, false);
                ((TextView) row.findViewById(R.id.itemName)).setText(it.name);
                ((TextView) row.findViewById(R.id.itemSub)).setText(it.isRoute()
                        ? it.pts.size() + " points · route"
                        : GeoUtil.fmtLatLng(it.pts.get(0)[0], it.pts.get(0)[1]));
                row.setOnClickListener(x -> { d.dismiss(); openSaved(it); });
                row.findViewById(R.id.itemMore).setOnClickListener(x -> {
                    PopupMenu pm = new PopupMenu(this, x);
                    pm.getMenu().add("Delete");
                    pm.setOnMenuItemClickListener(mi -> {
                        Store.remove(this, cur[0], idx);
                        render[0].run();
                        return true;
                    });
                    pm.show();
                });
                box.addView(row);
            }
            if (fav) { action.setText("+  Save current location"); action.setVisibility(View.VISIBLE); }
            else { action.setText("Clear history"); action.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE); }
        };
        tabFav.setOnClickListener(x -> { cur[0] = Store.FAVORITES; render[0].run(); });
        tabRec.setOnClickListener(x -> { cur[0] = Store.HISTORY; render[0].run(); });
        action.setOnClickListener(x -> {
            if (Store.FAVORITES.equals(cur[0])) { d.dismiss(); saveFavorite(); }
            else { Store.save(this, Store.HISTORY, new ArrayList<>()); render[0].run(); }
        });
        v.findViewById(R.id.btnSheetClose).setOnClickListener(x -> d.dismiss());
        render[0].run();
        d.setContentView(v);
        styleSheet(d);
        d.show();
    }

    private void openSaved(Store.Item it) {
        if (it.isRoute()) {
            selectMode(M_MULTI);
            pts.clear();
            pts.addAll(it.pts);
            redraw();
            zoomToPoints(it.pts);
        } else {
            selectMode(M_TELEPORT);
            double[] p = it.pts.get(0);
            showPlace(p[0], p[1], it.name);
        }
    }

    private void zoomToPoints(List<double[]> list) {
        if (list.isEmpty()) return;
        if (list.size() == 1) {
            map.getController().animateTo(new GeoPoint(list.get(0)[0], list.get(0)[1]), 16.0, 500L);
            return;
        }
        List<GeoPoint> gp = new ArrayList<>();
        for (double[] p : list) gp.add(new GeoPoint(p[0], p[1]));
        final BoundingBox bb = BoundingBox.fromGeoPointsSafe(gp);
        follow = false;
        map.post(() -> map.zoomToBoundingBox(bb.increaseByScale(1.4f), true));
    }

    // ---------------------------------------------------------------- marker graphics

    private Drawable makePin(String label, int color) {
        float d = getResources().getDisplayMetrics().density;
        int w = (int) (32 * d), h = (int) (42 * d);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float r = w / 2f - 2 * d, cx = w / 2f, cy = r + 2 * d;
        Path path = new Path();
        path.addCircle(cx, cy, r, Path.Direction.CW);
        path.moveTo(cx - r * 0.62f, cy + r * 0.72f);
        path.lineTo(cx, h - 1.5f * d);
        path.lineTo(cx + r * 0.62f, cy + r * 0.72f);
        path.close();
        p.setColor(0x33000000);
        c.save();
        c.translate(0, 1.2f * d);
        c.drawPath(path, p);
        c.restore();
        p.setColor(color);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * d);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, r - 1 * d, p);
        p.setStyle(Paint.Style.FILL);
        if (label.isEmpty()) {
            c.drawCircle(cx, cy, r * 0.32f, p);
        } else {
            p.setTextSize((label.length() > 2 ? 10 : 13) * d);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(label, cx, cy - (p.descent() + p.ascent()) / 2, p);
        }
        return new BitmapDrawable(getResources(), b);
    }

    private Drawable makeDot() {
        float d = getResources().getDisplayMetrics().density;
        int s = (int) (34 * d);
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x333355FF);
        c.drawCircle(s / 2f, s / 2f, s / 2f, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(s / 2f, s / 2f, 9 * d, p);
        p.setColor(getColor(R.color.brand_primary));
        c.drawCircle(s / 2f, s / 2f, 6.5f * d, p);
        return new BitmapDrawable(getResources(), b);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        map.onResume();
        engine.addListener(this);
        lastState = -1;
        onEngineUpdate();
    }

    @Override
    protected void onPause() {
        engine.removeListener(this);
        map.onPause();
        super.onPause();
    }
}
