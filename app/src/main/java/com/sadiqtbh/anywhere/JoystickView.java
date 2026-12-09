package com.sadiqtbh.anywhere;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Round virtual joystick. Reports x/y in -1..1 (y negative = up/north). */
public class JoystickView extends View {

    public interface OnMoveListener {
        void onMove(float x, float y);
    }

    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float kx, ky;
    private OnMoveListener listener;

    public JoystickView(Context c) { this(c, null); }

    public JoystickView(Context c, AttributeSet a) {
        super(c, a);
        int primary = c.getColor(R.color.brand_primary);
        base.setColor((primary & 0x00FFFFFF) | 0x22000000);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
        ring.setColor((primary & 0x00FFFFFF) | 0x88000000);
        knob.setColor(primary);
        knob.setShadowLayer(8f, 0f, 3f, 0x55000000);
        arrow.setColor((primary & 0x00FFFFFF) | 0xAA000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setOnMoveListener(OnMoveListener l) { listener = l; }

    private float radius() {
        return Math.min(getWidth(), getHeight()) / 2f - 6 * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = radius();
        c.drawCircle(cx, cy, r, base);
        c.drawCircle(cx, cy, r, ring);
        float a = r * 0.12f, o = r * 0.80f;
        for (int i = 0; i < 4; i++) {
            c.save();
            c.rotate(i * 90, cx, cy);
            Path p = new Path();
            p.moveTo(cx, cy - o - a);
            p.lineTo(cx - a, cy - o + a * 0.4f);
            p.lineTo(cx + a, cy - o + a * 0.4f);
            p.close();
            c.drawPath(p, arrow);
            c.restore();
        }
        float travel = r * 0.58f;
        c.drawCircle(cx + kx * travel, cy + ky * travel, r * 0.38f, knob);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE: {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                float dx = e.getX() - getWidth() / 2f, dy = e.getY() - getHeight() / 2f;
                float max = radius() * 0.58f;
                float d = (float) Math.hypot(dx, dy);
                if (d > max) {
                    dx = dx / d * max;
                    dy = dy / d * max;
                }
                kx = dx / max;
                ky = dy / max;
                if (listener != null) listener.onMove(kx, ky);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                kx = 0;
                ky = 0;
                if (listener != null) listener.onMove(0, 0);
                invalidate();
                performClick();
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() { return super.performClick(); }
}
