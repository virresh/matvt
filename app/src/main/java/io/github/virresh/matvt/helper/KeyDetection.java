package io.github.virresh.matvt.helper;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import io.github.virresh.matvt.R;
import io.github.virresh.matvt.services.MouseEventService;

public class KeyDetection extends AppCompatActivity {

    public static final String ACTION_KEY_EVENT = "io.github.virresh.matvt.ACTION_KEY_EVENT";
    public static final String EXTRA_KEY_EVENT = "extra_key_event";
    public static final String EXTRA_KEY_ACTION = "extra_key_action";

    private static volatile boolean detectionActive = false;

    private TextView textView;
    private KeyEventHandler keyEventHandler;
    private AlertDialog activeDialog;
    private Toast activeToast;

    public static boolean isActive() {
        return detectionActive;
    }

    private final BroadcastReceiver keyEventReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!ACTION_KEY_EVENT.equals(intent.getAction())) {
                return;
            }
            int action = intent.getIntExtra(EXTRA_KEY_ACTION, -1);
            KeyEvent event = extractKeyEvent(intent);
            if (event == null) {
                return;
            }
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_UNKNOWN
                        && event.getScanCode() > AppPreferences.NO_SCAN_CODE) {
                    textView.setText(AppPreferences.SCAN_CODE_PREFIX + event.getScanCode());
                } else {
                    textView.setText(String.valueOf(event.getKeyCode()));
                }
            } else if (action == KeyEvent.ACTION_UP) {
                textView.setText(" ");
            }
            keyEventHandler.handleKeyEvent(event);
        }
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_key_detection);
        textView = findViewById(R.id.pressed_key);
        AppPreferences appPreferences = new AppPreferences(this);
        keyEventHandler = new KeyEventHandler(appPreferences, new KeyEventHandler.BossKeyCandidateListener() {
            @Override
            public void onBossKeyDetected(int keyCode) {
                showChangeBossKeyDialog(keyCode);
            }

            @Override
            public void onBossKeyScanCodeDetected(int scanCode) {
                showChangeBossKeyScanCodeDialog(scanCode);
            }

            @Override
            public void onBossKeyRejected(int keyCode) {
                showRejectedBossKeyToast(keyCode);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        detectionActive = true;
        IntentFilter filter = new IntentFilter(ACTION_KEY_EVENT);
        LocalBroadcastManager.getInstance(this).registerReceiver(keyEventReceiver, filter);
    }

    @Override
    protected void onPause() {
        detectionActive = false;
        LocalBroadcastManager.getInstance(this).unregisterReceiver(keyEventReceiver);
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.dismiss();
        }
        keyEventHandler.cancelPendingConfirmation();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        detectionActive = false;
        super.onDestroy();
    }

    private void showToast(String message, int duration) {
        if (activeToast != null) {
            activeToast.cancel();
        }
        activeToast = Toast.makeText(this, message, duration);
        activeToast.show();
    }

    private void showRejectedBossKeyToast(int keyCode) {
        String message = keyCode <= KeyEvent.KEYCODE_UNKNOWN
                ? getString(R.string.boss_key_invalid_toast)
                : getString(R.string.boss_key_reserved_toast, keyCode);
        showToast(message, Toast.LENGTH_LONG);
    }

    private void showChangeBossKeyDialog(int keyCode) {
        if (isFinishing() || isDestroyed()) {
            keyEventHandler.cancelPendingConfirmation();
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Wolf_Alert_Disp);
        builder.setTitle(R.string.confirm_changes_title);
        builder.setMessage(getString(R.string.confirm_set_boss_key_message, keyCode));
        builder.setPositiveButton(R.string.yes, (dialogInterface, i) -> {
            if (!keyEventHandler.confirmBossKey(keyCode)) {
                showRejectedBossKeyToast(keyCode);
                dialogInterface.dismiss();
                return;
            }
            MouseEventService service = MouseEventService.getInstance();
            if (service != null) {
                service.updatePreferences();
            }
            showToast(getString(R.string.new_boss_key_toast, keyCode), Toast.LENGTH_SHORT);
            dialogInterface.dismiss();
            finish();
        });
        builder.setNegativeButton(R.string.no, (dialog, whichButton) -> {
            keyEventHandler.cancelPendingConfirmation();
            dialog.dismiss();
        });
        builder.setOnCancelListener(dialog -> keyEventHandler.cancelPendingConfirmation());
        activeDialog = builder.create();
        activeDialog.show();
    }

    private void showChangeBossKeyScanCodeDialog(int scanCode) {
        if (isFinishing() || isDestroyed()) {
            keyEventHandler.cancelPendingConfirmation();
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.Wolf_Alert_Disp);
        builder.setTitle(R.string.confirm_changes_title);
        builder.setMessage(getString(R.string.confirm_set_boss_key_scancode_message, scanCode));
        builder.setPositiveButton(R.string.yes, (dialogInterface, i) -> {
            if (!keyEventHandler.confirmBossKeyScanCode(scanCode)) {
                showRejectedBossKeyToast(KeyEvent.KEYCODE_UNKNOWN);
                dialogInterface.dismiss();
                return;
            }
            MouseEventService service = MouseEventService.getInstance();
            if (service != null) {
                service.updatePreferences();
            }
            showToast(getString(R.string.new_boss_key_scancode_toast, scanCode), Toast.LENGTH_SHORT);
            dialogInterface.dismiss();
            finish();
        });
        builder.setNegativeButton(R.string.no, (dialog, whichButton) -> {
            keyEventHandler.cancelPendingConfirmation();
            dialog.dismiss();
        });
        builder.setOnCancelListener(dialog -> keyEventHandler.cancelPendingConfirmation());
        activeDialog = builder.create();
        activeDialog.show();
    }

    @SuppressWarnings("deprecation")
    private static KeyEvent extractKeyEvent(Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return intent.getParcelableExtra(EXTRA_KEY_EVENT, KeyEvent.class);
        }
        return intent.getParcelableExtra(EXTRA_KEY_EVENT);
    }
}