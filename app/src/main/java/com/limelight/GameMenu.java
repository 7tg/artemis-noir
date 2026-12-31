package com.limelight;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.text.TextUtils;
import android.widget.Toast;

import com.limelight.binding.input.GameInputDevice;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.ui.QuickMenu;
import com.limelight.utils.KeyConfigHelper;
import com.limelight.utils.KeyMapper;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Provide options for ongoing Game Stream.
 * <p>
 * Shown on back action in game activity.
 */
public class GameMenu implements Game.GameMenuCallbacks {

    public static final long KEY_UP_DELAY = 25;
    private static final long TEST_GAME_FOCUS_DELAY = 10;

    public static final String PREF_NAME = "specialPrefs"; // SharedPreferences的名称

    public static final String KEY_NAME = "special_key"; // 要保存的键名称

    public static class MenuOption {
        private final String label;
        private final boolean withGameFocus;
        private final Runnable runnable;

        public MenuOption(String label, boolean withGameFocus, Runnable runnable) {
            this.label = label;
            this.withGameFocus = withGameFocus;
            this.runnable = runnable;
        }

        public MenuOption(String label, Runnable runnable) {
            this(label, false, runnable);
        }
    }

    private final Game game;
    private final Context dialogScreenContext;

    private QuickMenu currentDialog;
    private GameInputDevice device; // the controller that opened the menu, if any

    public GameMenu(Game game, Context dialogScreenContext) {
        this.game = game;
        this.dialogScreenContext = dialogScreenContext;
    }

    public GameMenu(Game game) {
        this.game = game;
        this.dialogScreenContext = game;
    }

    private String getString(int id) {
        return game.getResources().getString(id);
    }


    private void sendKeys(short[] keys) {
        game.sendKeys(keys);
    }

    private void runWithGameFocus(Runnable runnable) {
        // Ensure that the Game activity is still active (not finished)
        if (game.isFinishing()) {
            return;
        }
        // Check if the game window has focus again, if not try again after delay
        if (!game.hasWindowFocus() && dialogScreenContext instanceof Game) {
            new Handler().postDelayed(() -> runWithGameFocus(runnable), TEST_GAME_FOCUS_DELAY);
            return;
        }
        // Game Activity has focus, run runnable
        runnable.run();
    }

    /** Closes the menu and waits for the game to have focus again before running the action. */
    private QuickMenu.Item item(int icon, int title, Runnable action) {
        return new QuickMenu.Item(icon, getString(title), () -> runWithGameFocus(action));
    }

    private QuickMenu.Item toggle(int icon, int title, BooleanSupplier state, Runnable action) {
        return new QuickMenu.Item(icon, getString(title),
                () -> getString(state.getAsBoolean() ? R.string.quick_menu_on : R.string.quick_menu_off), false, action);
    }

    private QuickMenu.Item page(int icon, int title, Runnable showPage) {
        return new QuickMenu.Item(icon, getString(title), null, false, showPage);
    }

    private List<QuickMenu.Item> toItems(int icon, List<MenuOption> options) {
        List<QuickMenu.Item> items = new ArrayList<>();
        for (MenuOption option : options) {
            items.add(new QuickMenu.Item(icon, option.label,
                    option.withGameFocus ? () -> runWithGameFocus(option.runnable) : option.runnable));
        }
        return items;
    }

    /** Shows a second level page. Back returns to the first one. */
    private void showPage(int title, List<QuickMenu.Item> items) {
        currentDialog.setPage(Collections.singletonList(new QuickMenu.Section(getString(title), items)), this::showMainPage);
    }

    private void showSpecialKeysMenu() {
        List<MenuOption> options = new ArrayList<>();

        if(!PreferenceConfiguration.readPreferences(game).disableDefaultExtraKeys){
            options.add(new MenuOption(getString(R.string.game_menu_send_keys_esc),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_ESCAPE})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_f11),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_F11})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_f4),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_F4})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_enter),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_RETURN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_v),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_V})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_d),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_g),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_G})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_shift_tab),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_TAB})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_win_shift_left),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_LEFT})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f1),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F1})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_ctrl_alt_shift_f12),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL,KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_F12})));

            options.add(new MenuOption(getString(R.string.game_menu_send_keys_alt_b),
                    () -> sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_B})));
        }

        // Import custom shortcuts
        SharedPreferences preferences = game.getSharedPreferences(PREF_NAME, Activity.MODE_PRIVATE);
        String value = preferences.getString(KEY_NAME,"");

        if(!TextUtils.isEmpty(value)){
            try {
                KeyConfigHelper.ShortcutFile shortcutFile = KeyConfigHelper.parseShortcutFile(value);
                if (shortcutFile != null && shortcutFile.data != null && !shortcutFile.data.isEmpty()) {
                    List<KeyConfigHelper.Shortcut> data = shortcutFile.data;
                    for (KeyConfigHelper.Shortcut sc : data) {
                        List<String> keys = sc.keys;
                        short[] keyCodes = new short[keys.size()];

                        for (int i = 0; i < keys.size(); i++) {
                            String code = keys.get(i);
                            int keycode;

                            if (code.startsWith("0x")) {               // literal hex value
                                keycode = Integer.parseInt(code.substring(2), 16);
                            } else if (code.startsWith("VK_")) {       // symbolic constant in KeyMapper
                                Field field = KeyMapper.class.getDeclaredField(code);
                                keycode = field.getInt(null);
                            } else {                                   // unsupported
                                throw new IllegalArgumentException("Unknown key code: " + code);
                            }
                            keyCodes[i] = (short) keycode;
                        }

                        // Whatever MenuOption looks like in your project
                        MenuOption option = new MenuOption(sc.name, () -> sendKeys(keyCodes));
                        options.add(option);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(game,getString(R.string.wrong_import_format),Toast.LENGTH_SHORT).show();
            }
        }

        showPage(R.string.game_menu_send_keys, toItems(R.drawable.ic_quick_keyboard, options));
    }

    private void showMouseModes() {
        List<QuickMenu.Item> items = new ArrayList<>();
        for (Map.Entry<String, Runnable> mode : game.getMouseModes().entrySet()) {
            items.add(new QuickMenu.Item(R.drawable.ic_quick_touch, mode.getKey(), () -> runWithGameFocus(mode.getValue())));
        }
        showPage(R.string.game_menu_select_mouse_mode, items);
    }

    private void showAdvancedMenu() {
        List<QuickMenu.Item> items = new ArrayList<>();
        items.add(toggle(R.drawable.ic_quick_tune, R.string.quick_menu_floating_button, game::isFloatingButtonVisible, game::toggleFloatingButtonVisibility));
        items.add(item(R.drawable.ic_quick_keyboard, R.string.game_menu_toggle_keyboard_model, game::toggleKeyboardController));
        items.add(item(R.drawable.ic_quick_keyboard, R.string.game_menu_toggle_virtual_keyboard_model, game::toggleFullKeyboard));
        items.add(item(R.drawable.ic_quick_stats, R.string.game_menu_task_manager,
                () -> sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_ESCAPE})));
        items.add(toggle(R.drawable.ic_quick_touch, R.string.quick_menu_touch_sensitivity, game::isTouchSensitivityEnabled, game::switchTouchSensitivity));
        if (dialogScreenContext == game) {
            items.add(item(R.drawable.ic_quick_rotate, R.string.game_menu_rotate_screen, game::rotateScreen));
        }
        showPage(R.string.game_menu_advanced, items);
    }

    private void showServerCmds() {
        List<MenuOption> options = new ArrayList<>();
        ArrayList<String> serverCmds = game.getServerCmds();
        for (int i = 0; i < serverCmds.size(); i++) {
            final int index = i;
            options.add(new MenuOption(serverCmds.get(i), true, () -> game.sendExecServerCmd(index)));
        }
        showPage(R.string.game_menu_server_cmd, toItems(R.drawable.ic_quick_terminal, options));
    }

    private void showMainPage() {
        List<QuickMenu.Item> pc = new ArrayList<>();
        pc.add(page(R.drawable.ic_quick_keyboard, R.string.game_menu_send_keys, this::showSpecialKeysMenu));
        // Only Apollo has these
        if (!game.getServerCmds().isEmpty()) {
            pc.add(page(R.drawable.ic_quick_terminal, R.string.game_menu_server_cmd, this::showServerCmds));
        }
        pc.add(new QuickMenu.Item(R.drawable.ic_quick_close, getString(R.string.game_menu_disconnect), game::disconnect));
        pc.add(new QuickMenu.Item(R.drawable.ic_quick_power, getString(R.string.game_menu_quit_session), game::quit));

        List<QuickMenu.Item> quick = new ArrayList<>();
        if (dialogScreenContext == game) {
            quick.add(QuickMenu.BRIGHTNESS);
        }
        quick.add(toggle(R.drawable.ic_quick_stats, R.string.quick_menu_performance, game::isHUDEnabled, game::toggleHUD));
        if (game.allowChangeMouseMode) {
            quick.add(page(R.drawable.ic_quick_touch, R.string.game_menu_select_mouse_mode, this::showMouseModes));
        }
        if (!game.isOnExternalDisplay()) {
            quick.add(toggle(R.drawable.ic_quick_gamepad, R.string.quick_menu_onscreen_controller, game::isVirtualControllerEnabled, game::toggleVirtualController));
        }
        if (device != null) {
            quick.addAll(toItems(R.drawable.ic_quick_gamepad, device.getGameMenuOptions()));
        }
        quick.add(toggle(R.drawable.ic_quick_zoom, R.string.quick_menu_zoom, game::isZoomModeEnabled, game::toggleZoomMode));
        quick.add(item(R.drawable.ic_quick_keyboard, R.string.game_menu_toggle_keyboard, game::toggleKeyboard));
        quick.add(item(R.drawable.ic_quick_upload, R.string.game_menu_upload_clipboard, () -> game.sendClipboard(true)));
        quick.add(item(R.drawable.ic_quick_download, R.string.game_menu_fetch_clipboard, () -> game.getClipboard(0)));
        quick.add(page(R.drawable.ic_quick_tune, R.string.game_menu_advanced, this::showAdvancedMenu));

        currentDialog.setPage(Arrays.asList(
                new QuickMenu.Section(getString(R.string.quick_menu_pc), pc),
                new QuickMenu.Section(getString(R.string.quick_menu_controls), quick)), null);
    }

    public void showMenu(GameInputDevice device) {
        if (isMenuOpen()) {
            return;
        }
        this.device = device;
        currentDialog = new QuickMenu((Activity) dialogScreenContext);
        showMainPage();
        currentDialog.show();
    }

    @Override
    public void hideMenu() {
        if (currentDialog != null && currentDialog.isShowing()) {
            currentDialog.dismiss();
        }
        currentDialog = null;
    }

    @Override
    public boolean isMenuOpen() {
        return currentDialog != null && currentDialog.isShowing();
    }
}
