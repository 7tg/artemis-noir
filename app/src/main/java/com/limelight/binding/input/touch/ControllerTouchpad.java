package com.limelight.binding.input.touch;

import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;

import com.limelight.nvstream.jni.MoonBridge;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns the touchscreen into the touchpad of the first controller: the whole view is the touchpad.
 * A tap clicks it, holding still keeps it pressed, and anything else is only a touch.
 */
public class ControllerTouchpad {
    static final int MAX_TOUCHES = 2; // like the real one
    static final float CLICK_MAX_MOVE_DP = 32;
    static final long HOLD_DELAY_MS = 500;
    static final long CLICK_DURATION_MS = 200;

    public interface Output {
        void touch(byte type, int pointerId, float x, float y, float pressure);
        void button(boolean pressed);
    }

    private static class Touch {
        float startX, startY; // pixels
        float x, y; // 0..1
        boolean moved;
        Runnable hold;
    }

    private final Output output;
    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Integer, Touch> touches = new HashMap<>();
    private final Map<Integer, Touch> clicking = new HashMap<>(); // lifted, but kept down until the click ends
    private boolean held;
    private final Runnable endClick = this::endClick;

    public ControllerTouchpad(Output output, float density) {
        this.output = output;
        this.density = density;
    }

    public void onTouch(MotionEvent event, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }

        int index = event.getActionIndex();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cancel(); // in case the end of the previous gesture got lost
                // fall through
            case MotionEvent.ACTION_POINTER_DOWN:
                down(event.getPointerId(index), event.getX(index), event.getY(index), width, height);
                break;

            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    move(event.getPointerId(i), event.getX(i), event.getY(i), width, height);
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                up(event.getPointerId(index));
                break;

            case MotionEvent.ACTION_CANCEL:
                cancel();
                break;
        }
    }

    private void down(int id, float x, float y, int width, int height) {
        endClick(); // a quick second tap needs a click of its own
        if (touches.size() >= MAX_TOUCHES) {
            return;
        }

        Touch touch = new Touch();
        touch.startX = x;
        touch.startY = y;
        touch.x = clamp(x / width);
        touch.y = clamp(y / height);
        touch.hold = () -> {
            if (!touch.moved && !held) {
                held = true;
                output.button(true);
            }
        };
        touches.put(id, touch);
        output.touch(MoonBridge.LI_TOUCH_EVENT_DOWN, id, touch.x, touch.y, 1);
        handler.postDelayed(touch.hold, HOLD_DELAY_MS);
    }

    private void move(int id, float x, float y, int width, int height) {
        Touch touch = touches.get(id);
        if (touch == null) {
            return;
        }

        if (Math.hypot(x - touch.startX, y - touch.startY) >= CLICK_MAX_MOVE_DP * density) {
            touch.moved = true;
        }

        float newX = clamp(x / width);
        float newY = clamp(y / height);
        if (newX != touch.x || newY != touch.y) {
            touch.x = newX;
            touch.y = newY;
            output.touch(MoonBridge.LI_TOUCH_EVENT_MOVE, id, newX, newY, 1);
        }
    }

    private void up(int id) {
        Touch touch = touches.remove(id);
        if (touch == null) {
            return;
        }

        handler.removeCallbacks(touch.hold);
        if (held) {
            held = false;
            output.button(false);
            lift(id, touch);
        }
        else if (!touch.moved) {
            // The finger has to stay on the touchpad while it is clicked
            if (clicking.isEmpty()) {
                output.button(true);
            }
            clicking.put(id, touch);
            handler.removeCallbacks(endClick);
            handler.postDelayed(endClick, CLICK_DURATION_MS);
        }
        else {
            lift(id, touch);
        }
    }

    private void lift(int id, Touch touch) {
        output.touch(MoonBridge.LI_TOUCH_EVENT_UP, id, touch.x, touch.y, 0);
    }

    private void endClick() {
        handler.removeCallbacks(endClick);
        if (clicking.isEmpty()) {
            return;
        }
        output.button(false);
        for (Map.Entry<Integer, Touch> entry : clicking.entrySet()) {
            lift(entry.getKey(), entry.getValue());
        }
        clicking.clear();
    }

    /** Lets go of everything. */
    public void cancel() {
        endClick();
        if (held) {
            held = false;
            output.button(false);
        }
        for (Touch touch : touches.values()) {
            handler.removeCallbacks(touch.hold);
        }
        if (!touches.isEmpty()) {
            touches.clear();
            output.touch(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, 0, 0, 0, 0);
        }
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
