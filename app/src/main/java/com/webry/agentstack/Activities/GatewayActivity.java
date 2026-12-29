package com.webry.agentstack.Activities;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.webry.agentstack.BuildConfig;
import com.webry.agentstack.Gateway.Gateway;
import com.webry.agentstack.Gateway.GatewayStore;
import com.webry.agentstack.Gateway.GatewayWorker;
import com.webry.agentstack.Gateway.Phone;
import com.webry.agentstack.R;

/** The screen of a phone that a founder connected. It only shows what the server or Android really said. */
public class GatewayActivity extends AppCompatActivity {

    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable look = this::look;
    private GatewayStore store;
    private boolean visible, looking, described;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gateway);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        store = GatewayStore.of(this);
        text(R.id.version, "Agenstack " + BuildConfig.VERSION_NAME);
        findViewById(R.id.permissionButton).setOnClickListener(v -> ActivityCompat.requestPermissions(this, Phone.PERMISSIONS, 1));
        findViewById(R.id.batteryButton).setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        findViewById(R.id.disconnectButton).setOnClickListener(v -> new AlertDialog.Builder(this).setMessage(R.string.disconnect_question)
                .setPositiveButton(R.string.disconnect_yes, (d, w) -> new Thread(() -> {
                    Gateway.disconnect(getApplicationContext());
                    runOnUiThread(this::leave);
                }).start()).setNegativeButton(R.string.disconnect_no, null).show());
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        // The SIM or a permission may have changed while the app was closed.
        described = false;
        look();
    }

    @Override
    protected void onPause() {
        visible = false;
        clock.removeCallbacks(look);
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (!Phone.maySend(this)) {
            Toast.makeText(this, R.string.permission_blocked, Toast.LENGTH_LONG).show();
        }
    }

    /** While this screen is open it asks the server itself, so a late push does not hold up connecting. */
    private void look() {
        clock.removeCallbacks(look);
        show();
        if (looking || !visible) {
            return;
        }
        looking = true;
        boolean describe = !described;
        new Thread(() -> {
            boolean done = Gateway.work(getApplicationContext(), describe);
            if (!done) {
                GatewayWorker.soon(getApplicationContext());
            }
            runOnUiThread(() -> {
                looking = false;
                described |= done;
                if (isDestroyed()) {
                    return;
                }
                if (!store.connected()) {
                    Toast.makeText(this, R.string.was_removed, Toast.LENGTH_LONG).show();
                    leave();
                    return;
                }
                show();
                if (visible) {
                    clock.postDelayed(look, store.state().equals("active") ? 20000 : 5000);
                }
            });
        }).start();
    }

    private void leave() {
        if (!isFinishing()) {
            startActivity(new Intent(this, ConnectDeviceActivity.class));
            finish();
        }
    }

    private void show() {
        if (!store.connected()) {
            return;
        }
        String state = store.state();
        boolean active = state.equals("active"), waiting = state.equals("waiting");
        text(R.id.state, getString(active ? R.string.state_active : waiting ? R.string.state_waiting : R.string.state_confirmed));
        text(R.id.stateHelp, getString(active ? R.string.state_active_help : waiting ? R.string.state_waiting_help : R.string.state_confirmed_help));
        text(R.id.match, waiting ? store.match() : "");
        text(R.id.account, getString(R.string.account_label, store.account()));

        boolean may = Phone.maySend(this);
        StringBuilder sims = new StringBuilder();
        for (int slot = 0; slot < 2; slot++) {
            String operator = Phone.operator(this, slot);
            if (operator != null) {
                sims.append(sims.length() == 0 ? "" : "\n").append(getString(R.string.sim_line, slot + 1, operator));
            }
        }
        text(R.id.sims, !may ? "" : sims.length() == 0 ? getString(R.string.no_sim_line) : sims.toString());
        text(R.id.seen, getString(R.string.seen_line, DateUtils.getRelativeTimeSpanString(store.seen(), System.currentTimeMillis(), 0)));
        int left = store.unreported();
        text(R.id.unreported, left == 0 ? "" : getString(R.string.unreported_line, left));
        findViewById(R.id.permissionBox).setVisibility(may ? View.GONE : View.VISIBLE);
        PowerManager power = getSystemService(PowerManager.class);
        findViewById(R.id.batteryBox).setVisibility(power.isIgnoringBatteryOptimizations(getPackageName()) ? View.GONE : View.VISIBLE);

        StringBuilder list = new StringBuilder();
        for (GatewayStore.Line line : store.lines()) {
            list.append(list.length() == 0 ? "" : "\n\n").append(line.number).append("  ")
                    .append(DateUtils.formatDateTime(this, line.at, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_ALL))
                    .append("\n").append(step(line));
        }
        text(R.id.texts, list.length() == 0 ? getString(R.string.no_texts) : list.toString());
    }

    private String step(GatewayStore.Line line) {
        switch (line.step) {
            case "accepted":
                return getString(R.string.step_accepted);
            case "sent":
                return getString(R.string.step_sent);
            case "delivered":
                return getString(R.string.step_delivered);
            case "failed":
                return getString(R.string.step_failed, getString(reason(line.reason)));
            default:
                return getString(R.string.step_handed);
        }
    }

    private int reason(String reason) {
        switch (reason == null ? "" : reason) {
            case "no_sim":
                return R.string.reason_no_sim;
            case "no_permission":
                return R.string.reason_no_permission;
            case "no_service":
                return R.string.reason_no_service;
            case "radio_off":
                return R.string.reason_radio_off;
            case "expired":
                return R.string.reason_expired;
            case "bad_signature":
                return R.string.reason_bad_signature;
            case "limit":
                return R.string.reason_limit;
            default:
                return R.string.reason_other;
        }
    }

    /** An empty text takes no room. */
    private void text(int id, String text) {
        TextView view = findViewById(id);
        view.setText(text);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }
}
