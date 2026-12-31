package com.limelight.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.view.KeyEvent;

import com.limelight.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class QuickMenuTest {
    private final List<String> calls = new ArrayList<>();
    private Activity activity;
    private QuickMenu menu;

    private QuickMenu.Item item(String title, boolean closes) {
        return new QuickMenu.Item(R.drawable.ic_quick_tune, title, null, closes, () -> calls.add(title));
    }

    private void press(int keyCode) {
        menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
    }

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        menu = new QuickMenu(activity);
        menu.setPage(Arrays.asList(
                new QuickMenu.Section("One", Arrays.asList(item("a", false), item("b", true))),
                new QuickMenu.Section("Two", Collections.singletonList(QuickMenu.BRIGHTNESS))), null);
        menu.show();
    }

    @Test
    public void gamepadSelectsAndRuns() {
        press(KeyEvent.KEYCODE_BUTTON_A);
        assertTrue(menu.isShowing());
        press(KeyEvent.KEYCODE_DPAD_UP); // already at the top
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        press(KeyEvent.KEYCODE_BUTTON_A);
        assertFalse(menu.isShowing());
        assertEquals(Arrays.asList("a", "b"), calls);
    }

    @Test
    public void actionsRunOnRelease() {
        menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A));
        assertTrue(calls.isEmpty());
    }

    @Test
    public void leftAndRightChangeOnlyBrightness() {
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(-1f, activity.getWindow().getAttributes().screenBrightness, 0);
        for (int i = 0; i < 5; i++) {
            press(KeyEvent.KEYCODE_DPAD_DOWN); // stops at the end
        }
        for (int i = 0; i < 30; i++) {
            press(KeyEvent.KEYCODE_DPAD_LEFT);
        }
        assertEquals(0.01f, activity.getWindow().getAttributes().screenBrightness, 0.001f);
        press(KeyEvent.KEYCODE_DPAD_RIGHT);
        assertEquals(0.06f, activity.getWindow().getAttributes().screenBrightness, 0.001f);
        press(KeyEvent.KEYCODE_BUTTON_A); // nothing to run
        assertTrue(menu.isShowing());
    }

    @Test
    public void backLeavesThePageThenTheMenu() {
        menu.setPage(Collections.singletonList(new QuickMenu.Section("Sub", Collections.singletonList(item("c", true)))),
                () -> menu.setPage(Collections.singletonList(new QuickMenu.Section("Main", Collections.singletonList(item("d", true)))), null));
        press(KeyEvent.KEYCODE_BUTTON_B);
        assertTrue(menu.isShowing());
        menu.onBackPressed();
        assertFalse(menu.isShowing());
        assertTrue(calls.isEmpty());
    }
}
