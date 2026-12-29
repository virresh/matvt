package io.github.virresh.matvt.gui;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

import io.github.virresh.matvt.BuildConfig;
import io.github.virresh.matvt.R;
import io.github.virresh.matvt.engine.MouseEngineRegistry;
import io.github.virresh.matvt.engine.MouseEngineRegistry.EngineDescriptor;
import io.github.virresh.matvt.engine.MouseEngineRegistry.EngineRequirement;
import io.github.virresh.matvt.engine.shizuku.ShizukuUserServiceClient;
import io.github.virresh.matvt.helper.AccessibilityUtils;
import io.github.virresh.matvt.helper.AppPreferences;
import io.github.virresh.matvt.helper.KeyBindingValidator;
import io.github.virresh.matvt.helper.KeyDetection;
import io.github.virresh.matvt.services.MouseEventService;

public class GuiActivity extends AppCompatActivity {
    private static final String TAG_NAME = "MATVT_SERVICE";

    CountDownTimer repopulate;
    CheckBox cb_mouse_bordered, cb_disable_bossKey, cb_behaviour_bossKey, cb_hide_toasts;
    TextView gui_acc_perm, gui_acc_serv, gui_overlay_perm, gui_overlay_serv, gui_about;
    TextView gui_shizuku_perm, gui_shizuku_serv, gui_adb_hint;
    View row_acc_status, row_overlay_status, row_shizuku_status, row_adb_status;

    EditText et_boss_override, et_confirm_override;
    Button bt_saveBossKeyValue, bt_saveConfirmKeyValue;

    Spinner sp_mouse_icon, sp_engine_type;
    SeekBar dsbar_mouse_size;
    SeekBar dsbar_scroll_speed;

    MouseEventService mService;
    private AppPreferences appPreferences;

    public static final int ACTION_MANAGE_OVERLAY_PERMISSION_REQUEST_CODE = 701;
    public static final int ACTION_ACCESSIBILITY_PERMISSION_REQUEST_CODE = 702;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appPreferences = new AppPreferences(this);
        mService = MouseEventService.getInstance();
        setContentView(R.layout.activity_main_gui);
        row_acc_status = findViewById(R.id.row_acc_status);
        row_overlay_status = findViewById(R.id.row_overlay_status);
        row_shizuku_status = findViewById(R.id.row_shizuku_status);
        row_adb_status = findViewById(R.id.row_adb_status);

        gui_acc_perm = findViewById(R.id.gui_acc_perm);
        gui_acc_serv = findViewById(R.id.gui_acc_serv);
        gui_overlay_perm = findViewById(R.id.gui_overlay_perm);
        gui_overlay_serv = findViewById(R.id.gui_overlay_serv);
        gui_shizuku_perm = findViewById(R.id.gui_shizuku_perm);
        gui_shizuku_serv = findViewById(R.id.gui_shizuku_serv);
        gui_adb_hint = findViewById(R.id.gui_adb_hint);
        gui_about = findViewById(R.id.gui_about);

        bt_saveBossKeyValue = findViewById(R.id.bt_saveBossKey);
        et_boss_override = findViewById(R.id.et_boss_override);

        bt_saveConfirmKeyValue = findViewById(R.id.bt_saveConfirmKey);
        et_confirm_override = findViewById(R.id.et_confirm_override);

        cb_mouse_bordered = findViewById(R.id.cb_border_window);
        cb_hide_toasts = findViewById(R.id.cb_hide_toasts);
        cb_disable_bossKey = findViewById(R.id.cb_disable_bossKey);
        cb_behaviour_bossKey = findViewById(R.id.cb_behaviour_bossKey);

        sp_mouse_icon = findViewById(R.id.sp_mouse_icon);
        sp_engine_type = findViewById(R.id.sp_engine_type);
        dsbar_mouse_size = findViewById(R.id.dsbar_mouse_size);
        dsbar_scroll_speed = findViewById(R.id.dsbar_mouse_scspeed);

        // don't like to advertise in the product, but need to mention here
        // need to increase visibility of the open source version
        gui_about.setText("MATVT v" + BuildConfig.VERSION_NAME + "\nThis is an open source project. It's available for free and will always be. If you find issues / would like to help in improving this project, please contribute at \nhttps://github.com/virresh/matvt");

        // render icon style dropdown
        IconStyleSpinnerAdapter iconStyleSpinnerAdapter = new IconStyleSpinnerAdapter(
                this,
                R.layout.spinner_icon_text_gui,
                R.id.textView,
                IconStyleSpinnerAdapter.getResourceList()
        );
        sp_mouse_icon.setAdapter(iconStyleSpinnerAdapter);

        // render engine type dropdown dynamically with only engines available on this device
        MouseEngineRegistry engineRegistry = MouseEngineRegistry.getDefault();
        List<EngineDescriptor> engineDescriptors = engineRegistry.getAvailableDescriptors(
                this,
                appPreferences.getEngineType()
        );
        ArrayAdapter<EngineDescriptor> engineTypeAdapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_text_gui,
                engineDescriptors
        );
        engineTypeAdapter.setDropDownViewResource(R.layout.spinner_dropdown_text_gui);
        sp_engine_type.setAdapter(engineTypeAdapter);

        sanitizeStoredKeyBindings();
        checkValues(iconStyleSpinnerAdapter, engineRegistry, engineDescriptors);

        bt_saveBossKeyValue.setOnClickListener(view -> {
            String raw = et_boss_override.getText().toString().trim();
            if (raw.toUpperCase(java.util.Locale.US).startsWith(AppPreferences.SCAN_CODE_PREFIX)) {
                String scanDigits = raw.substring(AppPreferences.SCAN_CODE_PREFIX.length())
                        .replaceAll("[^0-9]", "");
                int scanCode;
                try {
                    scanCode = scanDigits.isEmpty() ? AppPreferences.NO_SCAN_CODE : Integer.parseInt(scanDigits);
                } catch (NumberFormatException e) {
                    scanCode = AppPreferences.NO_SCAN_CODE;
                }
                if (!KeyBindingValidator.isAllowedBossKeyScanCode(scanCode)) {
                    et_boss_override.setText(appPreferences.formatBossKeyDisplay());
                    Toast.makeText(GuiActivity.this, R.string.boss_key_invalid_toast, Toast.LENGTH_LONG).show();
                    return;
                }
                appPreferences.setBossKeyScanCode(scanCode);
                et_boss_override.setText(appPreferences.formatBossKeyDisplay());
                Toast.makeText(GuiActivity.this, getString(R.string.new_boss_key_scancode_toast, scanCode), Toast.LENGTH_SHORT).show();
                updateFromPreferences();
                return;
            }
            String dat = raw.replaceAll("[^0-9]", "");
            int keyValue;
            try {
                keyValue = dat.isEmpty() ? AppPreferences.DEFAULT_BOSS_KEY : Integer.parseInt(dat);
            } catch (NumberFormatException e) {
                et_boss_override.setText(appPreferences.formatBossKeyDisplay());
                Toast.makeText(GuiActivity.this, R.string.boss_key_invalid_toast, Toast.LENGTH_LONG).show();
                return;
            }
            if (!KeyBindingValidator.isAllowedBossKey(keyValue, appPreferences.getConfirmKeyValue())) {
                et_boss_override.setText(appPreferences.formatBossKeyDisplay());
                String message = keyValue <= android.view.KeyEvent.KEYCODE_UNKNOWN
                        ? getString(R.string.boss_key_invalid_toast)
                        : getString(R.string.boss_key_reserved_toast, keyValue);
                Toast.makeText(GuiActivity.this, message, Toast.LENGTH_LONG).show();
                return;
            }
            appPreferences.setOverrideStatus(keyValue != AppPreferences.DEFAULT_BOSS_KEY);
            appPreferences.setBossKeyValue(keyValue);
            Toast.makeText(GuiActivity.this, "New Boss key is : " + keyValue, Toast.LENGTH_SHORT).show();
            updateFromPreferences();
        });

        bt_saveConfirmKeyValue.setOnClickListener(view -> {
            String dat = et_confirm_override.getText().toString().replaceAll("[^0-9]", "");
            int keyValue;
            try {
                keyValue = dat.isEmpty() ? AppPreferences.DEFAULT_CONFIRM_KEY : Integer.parseInt(dat);
            } catch (NumberFormatException e) {
                et_confirm_override.setText(String.valueOf(appPreferences.getConfirmKeyValue()));
                Toast.makeText(GuiActivity.this, getString(R.string.confirm_key_reserved_toast, 0), Toast.LENGTH_LONG).show();
                return;
            }
            if (!KeyBindingValidator.isAllowedConfirmKey(keyValue, appPreferences.getBossKeyValue())) {
                et_confirm_override.setText(String.valueOf(appPreferences.getConfirmKeyValue()));
                Toast.makeText(GuiActivity.this, getString(R.string.confirm_key_reserved_toast, keyValue), Toast.LENGTH_LONG).show();
                return;
            }
            appPreferences.setConfirmKeyValue(keyValue);
            Toast.makeText(GuiActivity.this, "New confirm key is : " + keyValue, Toast.LENGTH_SHORT).show();
            updateFromPreferences();
        });

        sp_engine_type.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> adapterView, View view, int pos, long id) {
                EngineDescriptor descriptor = (EngineDescriptor) adapterView.getItemAtPosition(pos);
                if (descriptor != null && !descriptor.getId().equals(appPreferences.getEngineType())) {
                    appPreferences.setEngineType(descriptor.getId());
                    if (descriptor.requires(EngineRequirement.SHIZUKU_PERMISSION)) {
                        ShizukuUserServiceClient.ensurePermissionIfAvailable();
                    }
                    updateFromPreferences();
                    populateText();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> adapterView) {}
        });

        sp_mouse_icon.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> adapterView, View view, int pos, long id) {
                String style = iconStyleSpinnerAdapter.getItem(pos);
                if (style != null && !style.equals(appPreferences.getMouseIconPref())) {
                    appPreferences.setMouseIconPref(style);
                    updateFromPreferences();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> adapterView) {}
        });

        dsbar_mouse_size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    appPreferences.setMouseSizePref(progress);
                    updateFromPreferences();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        dsbar_scroll_speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    appPreferences.setScrollSpeed(progress);
                    updateFromPreferences();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        cb_mouse_bordered.setOnCheckedChangeListener((compoundButton, b) -> {
            appPreferences.setMouseBordered(b);
            updateFromPreferences();
        });

        cb_hide_toasts.setOnCheckedChangeListener((compoundButton, value) -> {
            appPreferences.setHideToastsOptionEnabled(value);
            updateFromPreferences();
        });

        cb_disable_bossKey.setOnCheckedChangeListener((compoundButton, value) -> {
            appPreferences.setBossKeyDisabled(value);
            updateFromPreferences();
        });

        cb_behaviour_bossKey.setOnCheckedChangeListener((compoundButton, value) -> {
            appPreferences.setBossKeyBehaviour(value);
            updateFromPreferences();
        });

        populateText();
        findViewById(R.id.gui_setup_perm).setOnClickListener(view -> askPermissions());
    }

    private void sanitizeStoredKeyBindings() {
        int storedConfirmKey = appPreferences.getConfirmKeyValue();
        if (storedConfirmKey <= android.view.KeyEvent.KEYCODE_UNKNOWN
                || KeyBindingValidator.isNavigationKey(storedConfirmKey)) {
            appPreferences.setConfirmKeyValue(AppPreferences.DEFAULT_CONFIRM_KEY);
            Toast.makeText(this, getString(R.string.confirm_key_reset_toast, storedConfirmKey), Toast.LENGTH_LONG).show();
            storedConfirmKey = AppPreferences.DEFAULT_CONFIRM_KEY;
        }
        int storedBossKey = appPreferences.getBossKeyValue();
        int storedBossScanCode = appPreferences.getBossKeyScanCode();
        if (!KeyBindingValidator.isAllowedBossKey(storedBossKey, storedBossScanCode, storedConfirmKey)) {
            appPreferences.setOverrideStatus(false);
            appPreferences.setBossKeyValue(AppPreferences.DEFAULT_BOSS_KEY);
            Toast.makeText(this, getString(R.string.boss_key_reset_toast, storedBossKey), Toast.LENGTH_LONG).show();
        }
    }

    private void checkValues(IconStyleSpinnerAdapter adapter,
                             MouseEngineRegistry engineRegistry,
                             List<EngineDescriptor> availableDescriptors) {
        et_boss_override.setText(appPreferences.formatBossKeyDisplay());
        et_confirm_override.setText(String.valueOf(appPreferences.getConfirmKeyValue()));

        String iconStyle = appPreferences.getMouseIconPref();
        int iconPosition = adapter.getPosition(iconStyle);
        sp_mouse_icon.setSelection(Math.max(iconPosition, 0), false);

        String engineType = appPreferences.getEngineType();
        sp_engine_type.setSelection(engineRegistry.indexOf(availableDescriptors, engineType), false);

        int mouseSize = appPreferences.getMouseSizePref();
        dsbar_mouse_size.setProgress(Math.max(Math.min(mouseSize, dsbar_mouse_size.getMax()), 0));

        int scrollSpeed = appPreferences.getScrollSpeed();
        dsbar_scroll_speed.setProgress(Math.max(Math.min(scrollSpeed, dsbar_scroll_speed.getMax()), 0));

        cb_mouse_bordered.setChecked(appPreferences.getMouseBordered());
        cb_hide_toasts.setChecked(appPreferences.isHideToastOptionEnabled());
        cb_disable_bossKey.setChecked(appPreferences.isBossKeyDisabled());
        cb_behaviour_bossKey.setChecked(appPreferences.isBossKeySetToToggle());
    }

    private EngineDescriptor getSelectedEngineDescriptor() {
        return MouseEngineRegistry.getDefault().resolve(appPreferences.getEngineType());
    }

    private void askPermissions() {
        EngineDescriptor descriptor = getSelectedEngineDescriptor();
        boolean needsOverlay = descriptor.requires(EngineRequirement.OVERLAY_PERMISSION)
                && AccessibilityUtils.isOverlayPermissionRequired();
        boolean needsAccessibility = descriptor.requires(EngineRequirement.ACCESSIBILITY_SERVICE);
        boolean needsShizuku = descriptor.requires(EngineRequirement.SHIZUKU_PERMISSION);

        if (needsOverlay && AccessibilityUtils.isOverlayDisabled(this)) {
            try {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                        ACTION_MANAGE_OVERLAY_PERMISSION_REQUEST_CODE);
            } catch (Exception unused) {
                Toast.makeText(this, "Overlay Permission Handler not Found", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (needsAccessibility && AccessibilityUtils.isAccessibilityDisabled(this)) {
            checkAccPerms();
            return;
        }
        if (needsShizuku && !ShizukuUserServiceClient.hasShizukuPermission()) {
            if (!ShizukuUserServiceClient.isShizukuRunning()) {
                Toast.makeText(this, "Start Shizuku first to grant Shizuku permission", Toast.LENGTH_SHORT).show();
            } else {
                ShizukuUserServiceClient.ensurePermissionIfAvailable();
            }
        }
    }

    private void checkAccPerms() {
        if (AccessibilityUtils.isAccessibilityDisabled(this)) {
            try {
                startActivityForResult(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                        ACTION_ACCESSIBILITY_PERMISSION_REQUEST_CODE);
            } catch (Exception exception) {
                Toast.makeText(this, "Accessibility Handler not Found", Toast.LENGTH_SHORT).show();
            }
        }
    }

    public void populateText() {
        EngineDescriptor descriptor = getSelectedEngineDescriptor();
        boolean needsAccessibility = descriptor.requires(EngineRequirement.ACCESSIBILITY_SERVICE);
        boolean needsOverlay = descriptor.requires(EngineRequirement.OVERLAY_PERMISSION)
                && AccessibilityUtils.isOverlayPermissionRequired();
        boolean needsShizuku = descriptor.requires(EngineRequirement.SHIZUKU_PERMISSION);
        boolean needsAdb = descriptor.requires(EngineRequirement.ADB_DEBUGGING);

        boolean overlayDisabled = AccessibilityUtils.isOverlayDisabled(this);
        boolean accessibilityDisabled = AccessibilityUtils.isAccessibilityDisabled(this);
        boolean shizukuRunning = needsShizuku && ShizukuUserServiceClient.isShizukuRunning();
        boolean shizukuGranted = needsShizuku && ShizukuUserServiceClient.hasShizukuPermission();

        row_acc_status.setVisibility(needsAccessibility ? View.VISIBLE : View.GONE);
        if (needsAccessibility) {
            gui_acc_perm.setText(accessibilityDisabled ? R.string.perm_acc_denied : R.string.perm_acc_allowed);
            gui_acc_serv.setText(accessibilityDisabled ? R.string.serv_acc_denied : R.string.serv_acc_allowed);
        }

        row_overlay_status.setVisibility(needsOverlay ? View.VISIBLE : View.GONE);
        if (needsOverlay) {
            gui_overlay_perm.setText(overlayDisabled ? R.string.perm_overlay_denied : R.string.perm_overlay_allowed);
            gui_overlay_serv.setText((overlayDisabled || accessibilityDisabled)
                    ? R.string.serv_overlay_denied
                    : R.string.serv_overlay_allowed);
        }

        row_shizuku_status.setVisibility(needsShizuku ? View.VISIBLE : View.GONE);
        if (needsShizuku) {
            gui_shizuku_perm.setText(shizukuGranted ? R.string.perm_shizuku_allowed : R.string.perm_shizuku_denied);
            gui_shizuku_serv.setText(shizukuRunning ? R.string.serv_shizuku_allowed : R.string.serv_shizuku_denied);
        }

        row_adb_status.setVisibility(needsAdb ? View.VISIBLE : View.GONE);

        boolean needsSetup = (needsAccessibility && accessibilityDisabled)
                || (needsOverlay && overlayDisabled)
                || (needsShizuku && !shizukuGranted);
        findViewById(R.id.gui_setup_perm).setVisibility(needsSetup ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == ACTION_MANAGE_OVERLAY_PERMISSION_REQUEST_CODE) {
            if (AccessibilityUtils.isOverlayDisabled(this)) {
                Toast.makeText(this, "Overlay Permissions Denied", Toast.LENGTH_SHORT).show();
            } else {
                updateFromPreferences();
                checkAccPerms();
            }
        }
        if (requestCode == ACTION_ACCESSIBILITY_PERMISSION_REQUEST_CODE) {
            if (AccessibilityUtils.isAccessibilityDisabled(this)) {
                Toast.makeText(this, "Accessibility Services not running", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        populateText();
        checkServiceStatus();

        if (et_boss_override != null) {
            et_boss_override.setText(appPreferences.formatBossKeyDisplay());
        }
        if (et_confirm_override != null) {
            et_confirm_override.setText(String.valueOf(appPreferences.getConfirmKeyValue()));
        }
    }

    @Override
    protected void onPause() {
        if (repopulate != null) {
            repopulate.cancel();
        }
        super.onPause();
    }

    private void checkServiceStatus() {
        if (repopulate != null) {
            repopulate.cancel();
        }
        repopulate = new CountDownTimer(2000, 2000) {
            @Override
            public void onTick(long l) {}

            @Override
            public void onFinish() {
                populateText();
                if (repopulate != null) {
                    repopulate.start();
                }
            }
        };
        repopulate.start();
    }

    private void updateFromPreferences() {
        if (mService == null) {
            mService = MouseEventService.getInstance();
        }
        if (mService == null) {
            Log.i(TAG_NAME, "Accessibility service is not connected. Changes will be applied next time it's started.");
        } else {
            mService.updatePreferences();
        }
    }

    public void callDetect(View view) {
        startActivity(new Intent(this, KeyDetection.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
