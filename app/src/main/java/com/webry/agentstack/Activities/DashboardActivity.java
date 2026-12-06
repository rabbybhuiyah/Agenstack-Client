package com.webry.agentstack.Activities;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.airbnb.lottie.LottieAnimationView;
import com.google.firebase.messaging.FirebaseMessaging;
import com.webry.agentstack.Adapter.SmsAdapter;
import com.webry.agentstack.Models.SmsModel;
import com.webry.agentstack.R;
import com.webry.agentstack.Utils.Constraints;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class DashboardActivity extends AppCompatActivity {

    private static final int REQUEST_NOTIFICATION_PERMISSION = 100;
    private static final int SMS_PERMISSION_REQUEST_CODE = 101;
    private final OkHttpClient client = new OkHttpClient();
    TextView sim1Operator, sim2Operator, serverURLTextView, ViewAllBTN;
    ImageView settingbtn;
    LottieAnimationView DeviceConnectionStatusAnimation;
    String deviceId;
    private RecyclerView smsRecyclerView;
    private List<SmsModel> smsList = new ArrayList<>();
    private SmsAdapter smsAdapter;
    private Dialog retryConnectServerDialog;
    private AlertDialog LoadingDialog;
    ImageView btn_exit;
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
        setContentView(R.layout.activity_dashboard);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);

        btn_exit = findViewById(R.id.btn_exit);
        ViewAllBTN = findViewById(R.id.ViewAllBTN);
        settingbtn = findViewById(R.id.btn_settings);
        sim1Operator = findViewById(R.id.sim1Operator);
        sim2Operator = findViewById(R.id.sim2Operator);
        DeviceConnectionStatusAnimation = findViewById(R.id.DeviceConnectionStatusAnimation);
        serverURLTextView = findViewById(R.id.serverURLTextView);


        if (!isInternetAvailable()) {
            showNoInternetDialog();
        } else {
            getDeviceStatus();
            showLoadingDialog();
            GetSsmsByDeviceID();
        }

        smsRecyclerView = findViewById(R.id.smsRecyclerView);
        smsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        smsAdapter = new SmsAdapter(this, smsList);
        smsRecyclerView.setAdapter(smsAdapter);



        //exit button when click
        btn_exit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showExitDialog();
            }
        });

        ViewAllBTN.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(DashboardActivity.this, HistoryActivity.class);
                startActivity(intent);
            }
        });
        //setting button click open setting activity
        settingbtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(DashboardActivity.this, SettingActivity.class);
                startActivity(intent);
            }
        });
        // Get device name (Manufacturer + Model)
        String manufacturer = Build.MANUFACTURER;
        String model = Build.MODEL;
        String deviceName = manufacturer + " " + model;

        // Get device ID (Android ID)
        deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);

        // Get Android version
        String androidVersion = Build.VERSION.RELEASE;

        // Get SIM operator names
        String sim1 = "N/A";
        String sim2 = "N/A";

        // Check permission before accessing subscription info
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
        } else {
            // You can request permission here if needed
        }
        sim1Operator.setText("Sim1: " + sim1);
        sim2Operator.setText("Sim2: " + sim2);


        // Subscribe to the "all-users" topic when the app starts
        FirebaseMessaging.getInstance().subscribeToTopic("all-users").addOnCompleteListener(task -> {
            String msg = task.isSuccessful() ? "Subscribed to all-users topic" : "Subscription failed";
            Log.d("FCM", msg);
        });

        //ask notification permission for androdi 13+
        requestNotificationPermissionIfNeeded();
        // Get strings
        String baseUrl = sharedPreferences.getString("base_url", null);
        String apiKey = sharedPreferences.getString("fatch_api_key", null);
    }
    @SuppressLint("HardwareIds")
    // We use ANDROID_ID here intentionally because:
    // 1. This app is self-hosted and does not use traditional login authentication.
    // 2. ANDROID_ID acts as a unique device identifier for device activation and deactivation.
    // 3. It helps prevent unauthorized access by ensuring only registered devices can use the service.
    // 4. The ID is stored securely on the user’s own server and is never shared with third parties.
    // 5. It is NOT used for advertising, analytics, or tracking purposes.
    // This approach is essential for maintaining system integrity and security in our use case.
    private void getDeviceStatus() {
        // Retrieve values from SharedPreferences
        SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);
        String BaseURL = sharedPreferences.getString("base_url", ""); // Default empty if not set
        String API_KEY = sharedPreferences.getString("fatch_api_key", "");
        // Get device ID (Android ID)
        deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);

        HttpUrl url = HttpUrl.parse(BaseURL + Constraints.CheckDeviceStatus).newBuilder().addQueryParameter("device_id", deviceId).build();

        Request request = new Request.Builder().url(url).addHeader("Content-Type", "application/json").addHeader("Authorization", Constraints.AuthType + API_KEY).get().build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    dismissLoadingDialogDialog();
                    Toast.makeText(DashboardActivity.this, "Connection failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    Log.e("API_ERROR", "Connection failed", e);
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    String responseBody = response.body().string();
                    Log.d("API_RESPONSE", "Raw response: " + responseBody);
                    JSONObject jsonResponse = new JSONObject(responseBody);

                    // Check if status exists
                    if (!jsonResponse.has("status")) {
                        throw new JSONException("Missing status field in response");
                    }

                    boolean status = jsonResponse.getBoolean("status");
                    String message = jsonResponse.optString("message", "No message provided");

                    runOnUiThread(() -> {
                        dismissLoadingDialogDialog();

                        if (jsonResponse.has("data")) {
                            try {
                                JSONObject data = jsonResponse.getJSONObject("data");
                                // Extract all data fields with optString to handle potential missing fields
                                String respDeviceName = data.optString("device_name", "");
                                String respDeviceId = data.optString("device_id", "");
                                String respFcmToken = data.optString("device_fcm_token", "");
                                String respAndroidVersion = data.optString("android_version", "");
                                String respDeviceType = data.optString("device_type", "");
                                String DeviceConnectionStatus = data.optString("status", "");
                                Log.d("API_RESPONSE", "device_name = " + respDeviceName + "\n" + "device_id = " + respDeviceId + "\n" + "device_fcm_token = " + respFcmToken + "\n" + "android_version = " + respAndroidVersion + "\n" + "device_type = " + respDeviceType + "\n" + "status = " + DeviceConnectionStatus);

                                if (status) {
                                    if (DeviceConnectionStatus.equals("1")) {
                                        Log.d("API_SUCCESS", message);
                                        DeviceConnectionStatusAnimation.setAnimation(R.raw.green_wifi);
                                        String cleanedUrl = BaseURL.replaceFirst("^(http://|https://)", "").replaceFirst("/$", "");
                                        serverURLTextView.setText("Server URL\n" + cleanedUrl);

                                    } else {
                                        showSeverRetryDialog();
                                    }
                                } else {
                                    Toast.makeText(DashboardActivity.this, message, Toast.LENGTH_LONG).show();
                                }
                            } catch (JSONException e) {
                                Toast.makeText(DashboardActivity.this, "Error parsing device data", Toast.LENGTH_SHORT).show();
                                Log.e("API_ERROR", "Error parsing device data", e);
                            }
                        } else {
                            // Response doesn't have data object
                            Toast.makeText(DashboardActivity.this, message, Toast.LENGTH_LONG).show();
                            Log.d("API_RESPONSE", "Response without data: " + message);
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        dismissLoadingDialogDialog();
                        Toast.makeText(DashboardActivity.this, "Error parsing response: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        Log.e("API_ERROR", "Error parsing response", e);
                    });
                }
            }
        });
    }
    @SuppressLint("HardwareIds")
    // We use ANDROID_ID here intentionally because:
    // 1. This app is self-hosted and does not use traditional login authentication.
    // 2. ANDROID_ID acts as a unique device identifier for device activation and deactivation.
    // 3. It helps prevent unauthorized access by ensuring only registered devices can use the service.
    // 4. The ID is stored securely on the user’s own server and is never shared with third parties.
    // 5. It is NOT used for advertising, analytics, or tracking purposes.
    // This approach is essential for maintaining system integrity and security in our use case.
    private void GetSsmsByDeviceID() {
        SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);
        String BaseURL = sharedPreferences.getString("base_url", "");
        String API_KEY = sharedPreferences.getString("fatch_api_key", "");
        deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);

        HttpUrl url = HttpUrl.parse(BaseURL + Constraints.GetSmsByDeviceID).newBuilder().addQueryParameter("device_id", deviceId).build();

        Request request = new Request.Builder().url(url).addHeader("Content-Type", "application/json").addHeader("Authorization", Constraints.AuthType + API_KEY).get().build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> {
                    dismissLoadingDialogDialog();
                    Toast.makeText(DashboardActivity.this, "Connection failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    Log.e("API_ERROR", "Connection failed", e);
                });
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    String responseBody = response.body().string();
                    Log.d("API_RESPONSE", "Raw response: " + responseBody);
                    JSONObject jsonResponse = new JSONObject(responseBody);

                    boolean status = jsonResponse.optBoolean("status", false);
                    String message = jsonResponse.optString("message", "No message provided");

                    runOnUiThread(() -> {
                        dismissLoadingDialogDialog();

                        if (status) {
                            try {
                                Object data = jsonResponse.get("data");
                                smsList.clear();

                                if (data instanceof JSONArray) {
                                    // Handle array response
                                    JSONArray smsArray = (JSONArray) data;
                                    if (smsArray.length() == 0) {
                                        Toast.makeText(DashboardActivity.this, "No SMS found", Toast.LENGTH_SHORT).show();
                                        smsAdapter.notifyDataSetChanged();
                                        return;
                                    }

                                    List<JSONObject> tempList = new ArrayList<>();
                                    for (int i = 0; i < smsArray.length(); i++) {
                                        tempList.add(smsArray.getJSONObject(i));
                                    }

                                    // Sort by ID descending (latest first)
                                    Collections.sort(tempList, (o1, o2) -> {
                                        int id1 = o1.optInt("id", 0);
                                        int id2 = o2.optInt("id", 0);
                                        return Integer.compare(id2, id1); // descending order
                                    });

                                    // Take top 5
                                    int limit = Math.min(4, tempList.size());
                                    for (int i = 0; i < limit; i++) {
                                        parseAndAddSms(tempList.get(i));
                                    }

                                } else if (data instanceof JSONObject) {
                                    // Handle single object response
                                    JSONObject smsObj = (JSONObject) data;
                                    parseAndAddSms(smsObj);
                                } else {
                                    Toast.makeText(DashboardActivity.this, "Unexpected data format", Toast.LENGTH_SHORT).show();
                                    Log.e("API_ERROR", "Unexpected data type: " + data.getClass().getSimpleName());
                                }

                                smsAdapter.notifyDataSetChanged();

                            } catch (JSONException e) {
                                Toast.makeText(DashboardActivity.this, "Error parsing SMS data", Toast.LENGTH_SHORT).show();
                                Log.e("API_ERROR", "JSON parse error", e);
                            }
                        } else {
                            Toast.makeText(DashboardActivity.this, message, Toast.LENGTH_SHORT).show();
                            Log.d("API_RESPONSE", "API responded with status false: " + message);
                        }
                    });

                } catch (Exception e) {
                    runOnUiThread(() -> {
                        dismissLoadingDialogDialog();
                        Toast.makeText(DashboardActivity.this, "Parsing error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        Log.e("API_ERROR", "Exception in onResponse", e);
                    });
                }
            }
        });
    }

    private void parseAndAddSms(JSONObject smsObj) throws JSONException {
        int id = smsObj.optInt("id");
        int device_id = smsObj.optInt("device_id");
        String sim = smsObj.optString("sim");
        String number = smsObj.optString("number");
        String sms = smsObj.optString("sms");
        int statusSms = smsObj.optInt("status");
        String date = smsObj.isNull("date") ? "N/A" : smsObj.optString("date");

        smsList.add(new SmsModel(id, device_id, sim, number, sms, statusSms, date));
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) { // API 33+
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {

                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATION_PERMISSION);
            } else {
//                Toast.makeText(this, "Notification permission already granted", Toast.LENGTH_SHORT).show();
            }
        } else {
        }
    }


    private void showLoadingDialog() {
        if (LoadingDialog == null) {
            AlertDialog.Builder builder = new AlertDialog.Builder(this);
            View dialogView = LayoutInflater.from(this).inflate(R.layout.loading_dialog, null);

            builder.setView(dialogView);
            builder.setCancelable(false); // Make dialog non-cancelable
            // Create the dialog
            LoadingDialog = builder.create();
            // Make background transparent and full width
            LoadingDialog.setOnShowListener(dialog -> {
                if (LoadingDialog.getWindow() != null) {
                    LoadingDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    LoadingDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                }
            });

        }

        if (!LoadingDialog.isShowing()) {
            LoadingDialog.show();
        }
    }

    private void dismissLoadingDialogDialog() {
        if (LoadingDialog != null && LoadingDialog.isShowing()) {
            LoadingDialog.dismiss();
        }
    }

    private void showSeverRetryDialog() {
        retryConnectServerDialog = new Dialog(this);
        retryConnectServerDialog.setContentView(R.layout.reload_dialog);
        retryConnectServerDialog.setCancelable(false);
        retryConnectServerDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        retryConnectServerDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);

        LinearLayout scanQRBTN = retryConnectServerDialog.findViewById(R.id.scanQRBTN);
        LinearLayout retryBTN = retryConnectServerDialog.findViewById(R.id.retryBTN);

        scanQRBTN.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);
                SharedPreferences.Editor editor = sharedPreferences.edit();
                editor.remove("device_connected");
                editor.remove("base_url");
                editor.remove("fatch_api_key");
                editor.apply();
                DeviceConnectionStatusAnimation.setAnimation(R.raw.red_wifi);
                serverURLTextView.setText("Server Disconnected");
                Toast.makeText(DashboardActivity.this, "Kindly enable your device from the admin panel", Toast.LENGTH_LONG).show();
                Intent intent = new Intent(DashboardActivity.this, ConnectDeviceActivity.class);
                startActivity(intent);
            }
        });

        retryBTN.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLoadingDialog();
                retryConnectServerDialog.dismiss();
                getDeviceStatus();
            }
        });

        retryConnectServerDialog.show();
    }


    @Override
    public void onBackPressed() {
        super.onBackPressed();
        showExitDialog();
    }

    private void showExitDialog() {
        // Create a dialog instance
        Dialog ExitDialog = new Dialog(this);
        // Set the content view to your custom layout
        ExitDialog.setContentView(R.layout.exit_dialog);
        // Set the dialog to be non-cancelable (background touch won't dismiss the dialog)
        ExitDialog.setCancelable(false);
        // Make the background transparent
        ExitDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        // Set dialog size to full screen
        ExitDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        // Set button listeners
        LinearLayout cancelButton = ExitDialog.findViewById(R.id.cancelButton);
        LinearLayout confirmButton = ExitDialog.findViewById(R.id.confirmButton);

        cancelButton.setOnClickListener(v -> ExitDialog.dismiss());
        confirmButton.setOnClickListener(v -> {
            finishAffinity();
        });
        // Show the dialog
        ExitDialog.show();
    }


    private void showNoInternetDialog() {
        // Create a dialog instance
        Dialog NoInternetDialog = new Dialog(this);
        // Set the content view to your custom layout
        NoInternetDialog.setContentView(R.layout.no_internet);
        // Set the dialog to be non-cancelable (background touch won't dismiss the dialog)
        NoInternetDialog.setCancelable(false);
        // Make the background transparent
        NoInternetDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        // Set dialog size to full screen
        NoInternetDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
//        // Set button listeners
        LinearLayout RetryButton = NoInternetDialog.findViewById(R.id.RetryButton);
        RetryButton.setOnClickListener(v -> {
            NoInternetDialog.dismiss();
            if (!isInternetAvailable()) {
                showNoInternetDialog();
            } else {
                getDeviceStatus();
                showLoadingDialog();
                GetSsmsByDeviceID();
            }
        });
        // Show the dialog
        NoInternetDialog.show();
    }


    public boolean isInternetAvailable() {
        ConnectivityManager connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager != null) {
            NetworkInfo activeNetworkInfo = connectivityManager.getActiveNetworkInfo();
            return activeNetworkInfo != null && activeNetworkInfo.isConnected();
        }
        return false;
    }

}