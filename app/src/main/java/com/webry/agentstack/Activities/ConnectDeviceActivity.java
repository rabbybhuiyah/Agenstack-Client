package com.webry.agentstack.Activities;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.messaging.FirebaseMessaging;
import com.webry.agentstack.Gateway.Gateway;
import com.webry.agentstack.Gateway.Phone;
import com.webry.agentstack.Gateway.Protocol;
import com.webry.agentstack.R;
import com.webry.agentstack.Utils.Constraints;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class ConnectDeviceActivity extends AppCompatActivity {

    private static final int SMS_PHONE_PERMISSION_REQUEST_CODE = 1002;
    private final OkHttpClient client = new OkHttpClient();
    String deviceName;
    String deviceId;
    String fcmToken;
    String androidVersion;
    String API_KEY;
    String BaseURL;
    private LinearLayout btnScanQR, askpermissionLayout, btnAskPermission, connectQRLayout;
    private EditText codeText;
    private AlertDialog connectingDialog;

    @SuppressLint("HardwareIds")
    // We use ANDROID_ID here intentionally because:
    // 1. This app is self-hosted and does not use traditional login authentication.
    // 2. ANDROID_ID acts as a unique device identifier for device activation and deactivation.
    // 3. It helps prevent unauthorized access by ensuring only registered devices can use the service.
    // 4. The ID is stored securely on the user’s own server and is never shared with third parties.
    // 5. It is NOT used for advertising, analytics, or tracking purposes.
    // This approach is essential for maintaining system integrity and security in our use case.

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_connect_device);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        // Get device ID (Android ID)
        deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
        // Get Android version
        androidVersion = Build.VERSION.RELEASE;
        getDeviceName();
        getFCMToken();

        connectQRLayout = findViewById(R.id.connectQRLayout);
        askpermissionLayout = findViewById(R.id.askpermissionLayout);
        btnAskPermission = findViewById(R.id.btnAskPermission);


        btnAskPermission.setOnClickListener(v -> askPermissions());
        findViewById(R.id.btnAppSettings).setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))));
        codeText = findViewById(R.id.codeText);
        findViewById(R.id.btnCode).setOnClickListener(v -> {
            String code = Protocol.code(codeText.getText().toString());
            if (code == null) {
                say(R.string.error_code);
            } else {
                connectWithCode(code);
            }
        });

        btnScanQR = findViewById(R.id.btnScanQR);
        Animation slideIn = AnimationUtils.loadAnimation(this, R.anim.slide_in_right_to_left);
        btnScanQR.startAnimation(slideIn);
        btnScanQR.setOnClickListener(v -> startQRScanner());
    }

    /** First the permissions, then the code: a phone that cannot send must not be connected. */
    @Override
    protected void onResume() {
        super.onResume();
        boolean ready = Phone.maySend(this);
        askpermissionLayout.setVisibility(ready ? GONE : VISIBLE);
        connectQRLayout.setVisibility(ready ? VISIBLE : GONE);
    }

    private void askPermissions() {
        ActivityCompat.requestPermissions(this, Phone.PERMISSIONS, SMS_PHONE_PERMISSION_REQUEST_CODE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (!Phone.maySend(this)) {
            // Android may show nothing at all, so say where the switch is.
            findViewById(R.id.permissionHelp).setVisibility(VISIBLE);
        }
    }

    private void say(int text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private void connectWithCode(String code) {
        showConnectingDialog();
        new Thread(() -> {
            String problem = Gateway.connect(getApplicationContext(), code);
            runOnUiThread(() -> {
                if (problem == null) {
                    // The old connection of this phone, if any, ends here.
                    getSharedPreferences("AppPrefs", MODE_PRIVATE).edit().remove("device_connected").remove("base_url").remove("fatch_api_key").apply();
                    startActivity(new Intent(this, GatewayActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    return;
                }
                if (isDestroyed()) {
                    return;
                }
                dismissConnectingDialog();
                connectQRLayout.setVisibility(VISIBLE);
                switch (problem) {
                    case "invalid_code":
                        say(R.string.error_invalid_code);
                        break;
                    case "no_sim":
                        say(R.string.error_no_sim);
                        break;
                    case "no_permission":
                        say(R.string.error_no_permission);
                        break;
                    case "offline":
                        say(R.string.error_offline);
                        break;
                    case "too_many":
                        say(R.string.error_too_many);
                        break;
                    default:
                        say(R.string.error_server);
                }
            });
        }).start();
    }

    public void getDeviceName() {
        String manufacturer = Build.MANUFACTURER;
        String model = Build.MODEL;
        deviceName = manufacturer + " " + model;
    }

    private void getFCMToken() {
        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        Log.w("FCM", "Fetching FCM registration token failed", task.getException());
                        return;
                    }
                    // Get new FCM registration token
                    String token = task.getResult();
                    fcmToken = token;
                });
    }


    private void startQRScanner() {
        Intent scannerIntent = new Intent(this, CustomScannerActivity.class);
        startActivityForResult(scannerIntent, 1); // Use any request code you prefer
        overridePendingTransition(R.anim.slide_in_right_to_left, R.anim.slide_out_right_to_left);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1 && resultCode == RESULT_OK) {
            String scannedResult = data.getStringExtra("SCAN_RESULT");
            String code = Protocol.code(scannedResult);
            if (code != null) {
                connectWithCode(code);
                return;
            }

            // A QR from the admin panel, the way phones were connected before.
            try {
                String matchPath = "/api/device/connect";
                Uri uri = Uri.parse(scannedResult);
                String apiKey = uri.getQueryParameter("api_key");
                if (!"https".equals(uri.getScheme()) || apiKey == null || !scannedResult.contains(matchPath)) {
                    say(R.string.error_qr);
                    return;
                }
                BaseURL = scannedResult.substring(0, scannedResult.indexOf(matchPath)) + "/";
                API_KEY = apiKey;
                showConnectingDialog();
                ConnectDevice();
            } catch (Exception e) {
                say(R.string.error_qr);
            }


        }

    }

    private void showConnectingDialog() {
        if (connectingDialog == null) {
            AlertDialog.Builder builder = new AlertDialog.Builder(this);
            View dialogView = LayoutInflater.from(this).inflate(R.layout.connecting, null);
            builder.setView(dialogView);
            builder.setCancelable(false);
            connectingDialog = builder.create();

            // Set transparent background for dialog window after it's created
            if (connectingDialog.getWindow() != null) {
                connectingDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
        }

        if (!connectingDialog.isShowing()) {
            connectingDialog.show();
            connectQRLayout.setVisibility(GONE);
        }
    }


    private void ConnectDevice() {
        // Get SIM operator names
        String sim1 = "N/A";
        String sim2 = "N/A";

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                SubscriptionManager subscriptionManager = (SubscriptionManager) getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                if (subscriptionManager != null) {
                    List<SubscriptionInfo> subscriptionInfoList = subscriptionManager.getActiveSubscriptionInfoList();
                    if (subscriptionInfoList != null) {
                        if (subscriptionInfoList.size() > 0) {
                            sim1 = subscriptionInfoList.get(0).getCarrierName().toString();
                        }
                        if (subscriptionInfoList.size() > 1) {
                            sim2 = subscriptionInfoList.get(1).getCarrierName().toString();
                        }
                    }
                }
            }
        }

        HttpUrl url = HttpUrl.parse(BaseURL + Constraints.ConnectDevice).newBuilder()
                .addQueryParameter("device_name", deviceName)
                .addQueryParameter("device_id", deviceId)
                .addQueryParameter("device_fcm_token", fcmToken)
                .addQueryParameter("android_version", androidVersion)
                .addQueryParameter("sim1", sim1)
                .addQueryParameter("sim2", sim2)
                .build();

        Request request = new Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", Constraints.AuthType + API_KEY)
                .get()
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    connectQRLayout.setVisibility(VISIBLE);
                    dismissConnectingDialog();
                    Toast.makeText(ConnectDeviceActivity.this, "Connection failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    Log.e("API_ERROR", "Connection failed", e);
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    String responseBody = response.body().string();

                    JSONObject jsonResponse = new JSONObject(responseBody);
                    boolean status = jsonResponse.optBoolean("status", false);
                    String message = jsonResponse.optString("message", "No message provided");

                    runOnUiThread(() -> {
                        connectQRLayout.setVisibility(VISIBLE);
                        dismissConnectingDialog();

                        if (!status) {
                            // If status is false (Unauthorized / Validation / Disabled)
                            Toast.makeText(ConnectDeviceActivity.this, message, Toast.LENGTH_LONG).show();
                            Log.e("API_ERROR", message);
                            return;
                        }

                        // If status true, check for data
                        if (jsonResponse.has("data")) {
                            try {
                                JSONObject data = jsonResponse.getJSONObject("data");
                                String deviceStatus = data.optString("status", "0");

                                if ("1".equals(deviceStatus)) {
                                    // Device enabled and connected successfully
                                    Toast.makeText(ConnectDeviceActivity.this, message, Toast.LENGTH_LONG).show();
                                    Log.d("API_SUCCESS", message);

                                    // Save connection details
                                    SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);
                                    SharedPreferences.Editor editor = sharedPreferences.edit();
                                    editor.putBoolean("device_connected", true);
                                    editor.putString("base_url", BaseURL);
                                    editor.putString("fatch_api_key", API_KEY);
                                    editor.apply();

                                    startActivity(new Intent(ConnectDeviceActivity.this, DashboardActivity.class));
                                    finish();
                                } else {
                                    // Device found but disabled
                                    Toast.makeText(ConnectDeviceActivity.this, "Please enable your device from the admin panel", Toast.LENGTH_LONG).show();
                                    Log.e("API_ERROR", "Device is disabled");
                                }
                            } catch (JSONException e) {
                                Toast.makeText(ConnectDeviceActivity.this, "Error parsing device data", Toast.LENGTH_SHORT).show();
                                Log.e("API_ERROR", "Error parsing device data", e);
                            }
                        } else {
                            // No device data returned
                            Toast.makeText(ConnectDeviceActivity.this, message, Toast.LENGTH_LONG).show();
                            Log.d("API_RESPONSE", "Response without data: " + message);
                        }
                    });

                } catch (Exception e) {
                    runOnUiThread(() -> {
                        connectQRLayout.setVisibility(VISIBLE);
                        dismissConnectingDialog();
                        Toast.makeText(ConnectDeviceActivity.this, "Error parsing response: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        Log.e("API_ERROR", "Error parsing response", e);
                    });
                }
            }
        });
    }


    private void dismissConnectingDialog() {
        if (connectingDialog != null && connectingDialog.isShowing()) {
            connectingDialog.dismiss();
        }
    }


    @Override
    protected void onDestroy() {
        dismissConnectingDialog();
        super.onDestroy();
    }
}
