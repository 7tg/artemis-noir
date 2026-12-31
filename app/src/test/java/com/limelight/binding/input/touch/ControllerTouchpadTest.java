package com.limelight.binding.input.touch;

import static org.junit.Assert.assertEquals;

import android.view.MotionEvent;

import com.limelight.nvstream.jni.MoonBridge;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.annotation.Config;


import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class)
public class ControllerTouchpadTest {
    private final List<String> log = new ArrayList<>();
    private final ControllerTouchpad pad = new ControllerTouchpad(new ControllerTouchpad.Output() {
        @Override
        public void touch(byte type, int id, float x, float y, float pressure) {
            String name = type == MoonBridge.LI_TOUCH_EVENT_DOWN ? "down" : type == MoonBridge.LI_TOUCH_EVENT_MOVE ? "move" :
                    type == MoonBridge.LI_TOUCH_EVENT_UP ? "up" : "cancel";
            log.add(name + id + "@" + x + "," + y);
        }

        @Override
        public void button(boolean pressed) {
            log.add(pressed ? "press" : "release");
        }
    }, 1);

    private void send(int action, float... xy) {
        int n = xy.length / 2;
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            props[i] = new MotionEvent.PointerProperties();
            props[i].id = i;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = xy[i * 2];
            coords[i].y = xy[i * 2 + 1];
        }
        pad.onTouch(MotionEvent.obtain(0, 0, action, n, props, coords, 0, 0, 1, 1, 0, 0, 0, 0), 1000, 500);
    }

    private void idle(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    private void expect(String... events) {
        assertEquals(Arrays.asList(events), log);
        log.clear();
    }

    @Test
    public void tapClicksWhileTheFingerIsStillDown() {
        send(MotionEvent.ACTION_DOWN, 500, 250);
        send(MotionEvent.ACTION_UP, 500, 250);
        expect("down0@0.5,0.5", "press");
        idle(ControllerTouchpad.CLICK_DURATION_MS);
        expect("release", "up0@0.5,0.5");
    }

    @Test
    public void doubleTapIsTwoClicks() {
        send(MotionEvent.ACTION_DOWN, 500, 250);
        send(MotionEvent.ACTION_UP, 500, 250);
        send(MotionEvent.ACTION_DOWN, 500, 250);
        send(MotionEvent.ACTION_UP, 500, 250);
        expect("down0@0.5,0.5", "press", "release", "up0@0.5,0.5", "down0@0.5,0.5", "press");
    }

    @Test
    public void swipeNeverClicks() {
        send(MotionEvent.ACTION_DOWN, 500, 250);
        send(MotionEvent.ACTION_MOVE, 750, 250);
        idle(1000);
        send(MotionEvent.ACTION_UP, 750, 250);
        idle(1000);
        expect("down0@0.5,0.5", "move0@0.75,0.5", "up0@0.75,0.5");
    }

    @Test
    public void holdPressesUntilLifted() {
        send(MotionEvent.ACTION_DOWN, 500, 250);
        idle(ControllerTouchpad.HOLD_DELAY_MS);
        expect("down0@0.5,0.5", "press");
        send(MotionEvent.ACTION_MOVE, 750, 250);
        send(MotionEvent.ACTION_UP, 750, 250);
        idle(1000);
        expect("move0@0.75,0.5", "release", "up0@0.75,0.5");
    }

    @Test
    public void twoFingersAtMostAndCancelReleasesAll() {
        int second = MotionEvent.ACTION_POINTER_DOWN | 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
        int third = MotionEvent.ACTION_POINTER_DOWN | 2 << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
        send(MotionEvent.ACTION_DOWN, 0, 0);
        send(second, 0, 0, 1000, 500);
        send(third, 0, 0, 1000, 500, 500, 250);
        expect("down0@0.0,0.0", "down1@1.0,1.0");
        send(MotionEvent.ACTION_CANCEL, 0, 0, 1000, 500, 500, 250);
        idle(1000);
        expect("cancel0@0.0,0.0");
    }
}
