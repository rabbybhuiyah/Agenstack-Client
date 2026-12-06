package com.webry.agentstack.Activities;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.webry.agentstack.Adapter.SmsAdapter;
import com.webry.agentstack.Models.SmsModel;
import com.webry.agentstack.R;
import com.webry.agentstack.Utils.Constraints;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class HistoryActivity extends AppCompatActivity {

    String deviceId;
    private AlertDialog LoadingDialog;
    private final OkHttpClient client = new OkHttpClient();
    private List<SmsModel> smsList = new ArrayList<>();
    private SmsAdapter smsAdapter;
    private RecyclerView smsRecyclerView;
    View BackArrow;
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_history);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        smsRecyclerView = findViewById(R.id.smsRecyclerView);
        smsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        smsAdapter = new SmsAdapter(this, smsList);
        smsRecyclerView.setAdapter(smsAdapter);
        BackArrow= findViewById(R.id.BackArrow);
        BackArrow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(HistoryActivity.this, DashboardActivity.class);
                startActivity(intent);
            }
        });
        showLoadingDialog();
        GetSsmsByDeviceID();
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
        extracted();

        HttpUrl url = HttpUrl.parse(BaseURL + Constraints.GetSmsByDeviceID).newBuilder()
                .addQueryParameter("device_id", deviceId)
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
                    dismissLoadingDialogDialog();
                    Toast.makeText(HistoryActivity.this, "Connection failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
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
                                        Toast.makeText(HistoryActivity.this, "No SMS found", Toast.LENGTH_SHORT).show();
                                        smsAdapter.notifyDataSetChanged();
                                        return;
                                    }

                                    for (int i = 0; i < smsArray.length(); i++) {
                                        JSONObject smsObj = smsArray.getJSONObject(i);
                                        parseAndAddSms(smsObj);
                                    }
                                } else if (data instanceof JSONObject) {
                                    // Handle single object response
                                    JSONObject smsObj = (JSONObject) data;
                                    parseAndAddSms(smsObj);
                                } else {
                                    Toast.makeText(HistoryActivity.this, "Unexpected data format", Toast.LENGTH_SHORT).show();
                                    Log.e("API_ERROR", "Unexpected data type: " + data.getClass().getSimpleName());
                                }

                                smsAdapter.notifyDataSetChanged();

                            } catch (JSONException e) {
                                Toast.makeText(HistoryActivity.this, "Error parsing SMS data", Toast.LENGTH_SHORT).show();
                                Log.e("API_ERROR", "JSON parse error", e);
                            }
                        } else {
                            Toast.makeText(HistoryActivity.this, message, Toast.LENGTH_SHORT).show();
                            Log.d("API_RESPONSE", "API responded with status false: " + message);
                        }
                    });

                } catch (Exception e) {
                    runOnUiThread(() -> {
                        dismissLoadingDialogDialog();
                        Toast.makeText(HistoryActivity.this, "Parsing error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        Log.e("API_ERROR", "Exception in onResponse", e);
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
    private void extracted() {
        deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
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


}