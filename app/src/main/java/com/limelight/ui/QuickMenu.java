package com.limelight.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextClock;
import android.widget.TextView;

import com.limelight.R;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * A panel on the right side of the stream, for touch and gamepad. It draws its own selection instead of
 * using view focus, so it looks the same whether it was opened by touch or by a controller.
 */
public class QuickMenu extends Dialog {
    private static final float BRIGHTNESS_STEP = 0.05f;

    public static class Item {
        final int icon;
        final String title;
        final Supplier<String> subtitle;
        final boolean closes;
        final Runnable action;

        /** Closes the menu, then runs the action. */
        public Item(int icon, String title, Runnable action) {
            this(icon, title, null, true, action);
        }

        /** @param subtitle read again after every action, may be null */
        public Item(int icon, String title, Supplier<String> subtitle, boolean closes, Runnable action) {
            this.icon = icon;
            this.title = title;
            this.subtitle = subtitle;
            this.closes = closes;
            this.action = action;
        }
    }

    public static class Section {
        final String title;
        final List<Item> items;

        public Section(String title, List<Item> items) {
            this.title = title;
            this.items = items;
        }
    }

    /** Stands in for the screen brightness slider in a section. */
    public static final Item BRIGHTNESS = new Item(R.drawable.ic_quick_brightness, "", null, false, null);

    private static class Row {
        Item item;
        View view;
        TextView subtitle;
    }

    private final Activity activity;
    private final float density;
    private final List<Row> rows = new ArrayList<>();
    private int selected;
    private SeekBar brightnessBar;
    private Runnable onBack;

    public QuickMenu(Activity activity) {
        super(activity, R.style.QuickMenu);
        this.activity = activity;
        this.density = activity.getResources().getDisplayMetrics().density;
        setCanceledOnTouchOutside(true);
        setOnKeyListener((dialog, keyCode, event) -> handleKey(keyCode, event.getAction() == KeyEvent.ACTION_DOWN));
    }

    /**
     * Replaces everything in the menu.
     * @param onBack what the back button does, or null to close the menu
     */
    public void setPage(List<Section> sections, Runnable onBack) {
        this.onBack = onBack;
        rows.clear();
        brightnessBar = null;

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(18), px(16), px(18), px(20));
        list.addView(createStatus(), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(24)));
        for (Section section : sections) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = px(16);
            params.bottomMargin = px(4);
            list.addView(createText(section.title, 15), params);
            for (Item item : section.items) {
                addRow(list, item);
            }
        }

        ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setFocusable(false); // else Android tints the whole panel as focused
        scrollView.addView(list);
        setContentView(scrollView);

        Window window = getWindow();
        window.setGravity(Gravity.END);
        window.setLayout(Math.min(px(350), (int)(activity.getResources().getDisplayMetrics().widthPixels * 0.85f)),
                WindowManager.LayoutParams.MATCH_PARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Use the full height, also where the hidden status bar would be
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.setFitInsetsTypes(0);
            window.setAttributes(attributes);
        }

        select(0);
        refresh();
    }

    private int px(int dp) {
        return Math.round(dp * density);
    }

    private TextView createText(String text, int sp) {
        TextView view = new TextView(activity);
        view.setText(text);
        styleText(view, sp);
        return view;
    }

    private void styleText(TextView view, int sp) {
        view.setTextColor(Color.WHITE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setMaxLines(1);
        view.setEllipsize(TextUtils.TruncateAt.END);
    }

    /** Battery and time, because the stream hides the status bar. */
    private View createStatus() {
        LinearLayout status = new LinearLayout(activity);
        status.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        Intent battery = activity.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery != null && battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 /
                    Math.max(1, battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            TextView text = createText(activity.getString(R.string.quick_menu_battery, level), 16);
            if (battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
                text.setTextColor(0xFF3DDC84);
            }
            else if (level <= 15) {
                text.setTextColor(0xFFFF5252);
            }
            status.addView(text);
        }

        TextClock clock = new TextClock(activity);
        styleText(clock, 16);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMarginStart(px(18));
        status.addView(clock, params);
        return status;
    }

    private void addRow(LinearLayout list, Item item) {
        int index = rows.size();
        Row row = new Row();
        row.item = item;

        LinearLayout view = new LinearLayout(activity);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(px(18), 0, px(18), 0);
        ImageView icon = new ImageView(activity);
        icon.setImageResource(item.icon);
        view.addView(icon, new LinearLayout.LayoutParams(px(26), px(26)));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        if (item == BRIGHTNESS) {
            view.setContentDescription(activity.getString(R.string.quick_menu_brightness));
            brightnessBar = createBrightnessBar(index);
            params.setMarginStart(px(8));
            view.addView(brightnessBar, params);
        }
        else {
            view.setContentDescription(item.title);
            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView title = createText(item.title, 16);
            title.setMaxLines(item.subtitle == null ? 2 : 1);
            texts.addView(title);
            if (item.subtitle != null) {
                row.subtitle = createText("", 13);
                row.subtitle.setTextColor(0xFFA9ABB5);
                texts.addView(row.subtitle);
            }
            params.setMarginStart(px(20));
            view.addView(texts, params);
            view.setOnClickListener(v -> {
                select(index);
                activate();
            });
            view.setFocusable(false);
        }

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(58));
        rowParams.topMargin = px(8);
        list.addView(view, rowParams);
        row.view = view;
        rows.add(row);
    }

    private SeekBar createBrightnessBar(int index) {
        SeekBar bar = new SeekBar(activity);
        bar.setMax(100);
        bar.setFocusable(false);
        bar.setProgressTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    setBrightness(progress / 100f);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                select(index);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        return bar;
    }

    /** Only for this screen, until the stream ends. */
    private void setBrightness(float value) {
        WindowManager.LayoutParams attributes = activity.getWindow().getAttributes();
        attributes.screenBrightness = Math.max(0.01f, Math.min(1, value));
        activity.getWindow().setAttributes(attributes);
    }

    private float getBrightness() {
        float brightness = activity.getWindow().getAttributes().screenBrightness;
        return brightness >= 0 ? brightness :
                Settings.System.getInt(activity.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128) / 255f;
    }

    private void select(int index) {
        selected = index;
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).view.setBackgroundResource(i == index ? R.drawable.quick_menu_row_selected : R.drawable.quick_menu_row);
        }
        if (index < rows.size()) {
            View view = rows.get(index).view;
            // With some room, so that a section's title scrolls into view as well
            view.requestRectangleOnScreen(new Rect(0, -px(40), view.getWidth(), view.getHeight() + px(16)), false);
        }
    }

    private void refresh() {
        for (Row row : rows) {
            if (row.subtitle != null) {
                row.subtitle.setText(row.item.subtitle.get());
            }
        }
        if (brightnessBar != null) {
            brightnessBar.setProgress(Math.round(getBrightness() * 100));
        }
    }

    private void activate() {
        if (selected >= rows.size() || rows.get(selected).item.action == null) {
            return;
        }
        Item item = rows.get(selected).item;
        if (item.closes) {
            dismiss();
        }
        item.action.run();
        refresh();
    }

    private void slide(float by) {
        if (selected < rows.size() && rows.get(selected).item == BRIGHTNESS) {
            setBrightness(getBrightness() + by);
            refresh();
        }
    }

    /** Actions run on release, so that the release can't reach the game behind the menu. */
    private boolean handleKey(int keyCode, boolean down) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down && selected > 0) {
                    select(selected - 1);
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down && selected < rows.size() - 1) {
                    select(selected + 1);
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) {
                    slide(keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -BRIGHTNESS_STEP : BRIGHTNESS_STEP);
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (!down) {
                    activate();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
                if (!down) {
                    onBackPressed();
                }
                return true;
            default:
                return false;
        }
    }

    @Override
    public void onBackPressed() {
        if (onBack != null) {
            onBack.run();
        }
        else {
            dismiss();
        }
    }

    @Override
    public void show() {
        // Without this the system bars flash in when the menu takes focus
        Window window = getWindow();
        window.setFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        super.show();
        window.getDecorView().setSystemUiVisibility(activity.getWindow().getDecorView().getSystemUiVisibility());
        window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
    }
}
