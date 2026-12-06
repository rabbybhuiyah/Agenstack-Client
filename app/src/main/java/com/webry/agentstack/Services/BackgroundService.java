package com.webry.agentstack.Services;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import com.webry.agentstack.Utils.Constraints;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class BackgroundService extends FirebaseMessagingService {
    private static final String TAG = "BackgroundService";
    private static final String DEFAULT_CHANNEL_ID = "fcm_default_channel";
    private final Map<String, BroadcastReceiver> sentReceivers = new HashMap<>();
    private final Map<String, BroadcastReceiver> deliveredReceivers = new HashMap<>();
    private final OkHttpClient client = new OkHttpClient();
    private SharedPreferences sharedPreferences;
    private BroadcastReceiver sentReceiver;
    private BroadcastReceiver deliveredReceiver;
    private boolean receiversRegistered = false;

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "Service onCreate() called");
        sharedPreferences = getSharedPreferences("FCM_Prefs", MODE_PRIVATE);
        //create default nitificaiton this will work future, currently no need
//        createDefaultNotificationChannel();
    }


    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);
        Log.d(TAG, "========== NEW FCM MESSAGE RECEIVED ==========");


        // Log the entire remote message
        Log.d(TAG, "From: " + remoteMessage.getFrom());
        Log.d(TAG, "Message ID: " + remoteMessage.getMessageId());
        Log.d(TAG, "Message Type: " + remoteMessage.getMessageType());
        Log.d(TAG, "Sent Time: " + remoteMessage.getSentTime());
        Log.d(TAG, "TTL: " + remoteMessage.getTtl());
        Log.d(TAG, "Original Priority: " + remoteMessage.getOriginalPriority());
        Log.d(TAG, "Priority: " + remoteMessage.getPriority());
        Log.d(TAG, "Collapse Key: " + remoteMessage.getCollapseKey());

        // Handle notification payload
        if (remoteMessage.getNotification() != null) {
            RemoteMessage.Notification notification = remoteMessage.getNotification();
            Log.d(TAG, "Notification Payload:");
            Log.d(TAG, " - Title: " + notification.getTitle());
            Log.d(TAG, " - Body: " + notification.getBody());
            Log.d(TAG, " - Icon: " + notification.getIcon());
            Log.d(TAG, " - Sound: " + notification.getSound());
            Log.d(TAG, " - Tag: " + notification.getTag());
            Log.d(TAG, " - Color: " + notification.getColor());
            Log.d(TAG, " - Click Action: " + notification.getClickAction());
            Log.d(TAG, " - Channel ID: " + notification.getChannelId());
        } else {
            Log.d(TAG, "No notification payload");
        }

        // Handle data payload
        if (remoteMessage.getData().size() > 0) {
            Log.d(TAG, "Data Payload (" + remoteMessage.getData().size() + " items):");
            for (Map.Entry<String, String> entry : remoteMessage.getData().entrySet()) {
                Log.d(TAG, " - " + entry.getKey() + ": " + entry.getValue());
            }
        } else {
            Log.d(TAG, "No data payload");
        }

        // Extract title and body
        String title = null;
        String body = null;

        // First try notification payload
        if (remoteMessage.getNotification() != null) {
            title = remoteMessage.getNotification().getTitle();
            body = remoteMessage.getNotification().getBody();
            Log.d(TAG, "Extracted from notification payload - Title: " + title + ", Body: " + body);
        }

        // Then try data payload (will override if notification payload was empty)
        if (remoteMessage.getData().size() > 0) {
            if (remoteMessage.getData().containsKey("title")) {
                title = remoteMessage.getData().get("title");
                Log.d(TAG, "Extracted title from data: " + title);
            }
            if (remoteMessage.getData().containsKey("body")) {
                body = remoteMessage.getData().get("body");
                Log.d(TAG, "Extracted body from data: " + body);
            }
        }

        // Log final extracted values
        Log.d(TAG, "Final extracted values - Title: " + title + ", Body: " + body);
        // Get current value or 0 if first time
        int totalFCMReceived = sharedPreferences.getInt("TotalFCMReceived", 0);
        // Increment by 1
        totalFCMReceived++;
        Log.d(TAG, "Total FCM " + totalFCMReceived);
        // Save updated value back to SharedPreferences
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putInt("TotalFCMReceived", totalFCMReceived);
        editor.apply();
        // Check and show toast
        if (totalFCMReceived > 0) {
            Log.d(TAG, "Total FCM " + totalFCMReceived + "Starting Checking Server");
            checkToServer();
        } else {
            Log.d(TAG, "Total FCM " + totalFCMReceived + "no need check server");
        }


    }

    public void checkToServer() {
        // Access SharedPreferences again (safe for inner thread)
        SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);
        int totalFCMReceived = sharedPreferences.getInt("TotalFCMReceived", 0);
        // Decrement only if > 0
        if (totalFCMReceived > 0) {
            totalFCMReceived--;
        }
        // Log and save back
        Log.d("SMS_API", "Total FCM after decrement: " + totalFCMReceived);
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putInt("TotalFCMReceived", totalFCMReceived);
        editor.apply();

        // Retrieve values from SharedPreferences
        String BaseURL = sharedPreferences.getString("base_url", "");
        String API_KEY = sharedPreferences.getString("fatch_api_key", "");

        HttpUrl url = HttpUrl.parse(BaseURL + Constraints.GetSMSFromServer).newBuilder().build();

        Request request = new Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", Constraints.AuthType + API_KEY)
                .get()
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e("SMS_API_ERROR", "Connection failed", e);
                // Handle connection failure (e.g., show retry option)
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try {
                    String responseBody = response.body().string();
                    Log.d("SMS_API_RESPONSE", "Raw response: " + responseBody);
                    JSONObject jsonResponse = new JSONObject(responseBody);

                    if (!jsonResponse.has("status")) {
                        throw new JSONException("Missing status field in response");
                    }

                    boolean rootStatus = jsonResponse.getBoolean("status");

                    if (rootStatus) {
                        // STATUS TRUE - LOGIN/SUCCESS CASE
                        try {
                            JSONObject messageObj = jsonResponse.getJSONObject("message");
                            // Extract all SMS data
                            String message_id = messageObj.optString("id", "");
                            String deviceId = messageObj.optString("device_id", "");
                            String sim = messageObj.optString("sim", "");
                            String number = messageObj.optString("number", "");
                            String smsText = messageObj.optString("sms", "");
                            String statusCode = messageObj.optString("status", "");

                            int id = 0;
                            try {
                                id = Integer.parseInt(message_id);
                            } catch (NumberFormatException e) {
                                Log.e("API_ERROR", "Failed to convert message_id to integer: " + message_id);
                                // id remains 0 if conversion fails
                            }
                            Log.d("SMS_API_SUCCESS", "SMS Received - Number: " + number + ", Text: " + smsText);
                            int simSlot;
                            if (sim.equals("sim1")) {
                                simSlot = 0;
                            } else if (sim.equals("sim2")) {
                                simSlot = 1;
                            } else {
                                simSlot = 0;
                            }
                            sendSms(number, simSlot, smsText, id);
                        } catch (JSONException e) {
                            Log.e("SMS_API_ERROR", "Error parsing SMS data", e);
                        }
                    } else {
                        // STATUS FALSE - FAILURE CASE
                        String errorMessage = jsonResponse.optString("message", "No SMS available");
                        Log.d("SMS_API_FAILURE", errorMessage);
                    }
                } catch (Exception e) {
                    Log.e("SMS_API_ERROR", "Response parsing error", e);
                }
            }
        });
    }


    public void sendSms(String operatorNumber, int simSlot, String messageBody, int id) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED
                || ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            Log.d("SMS_SEND", "Missing SMS or Phone permissions");
            return;
        }

        SubscriptionManager subscriptionManager = (SubscriptionManager) getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
        List<SubscriptionInfo> subscriptionInfoList = subscriptionManager.getActiveSubscriptionInfoList();

        if (subscriptionInfoList != null && subscriptionInfoList.size() > simSlot) {
            SubscriptionInfo simInfo = subscriptionInfoList.get(simSlot);
            int subscriptionId = simInfo.getSubscriptionId();

            SmsManager smsManager = SmsManager.getSmsManagerForSubscriptionId(subscriptionId);

            String SENT = "SMS_SENT_" + simSlot + "_" + System.currentTimeMillis(); // Unique action
            String DELIVERED = "SMS_DELIVERED_" + simSlot + "_" + System.currentTimeMillis(); // Unique action

            PendingIntent sentPI = PendingIntent.getBroadcast(this, 0, new Intent(SENT), PendingIntent.FLAG_IMMUTABLE);
            PendingIntent deliveredPI = PendingIntent.getBroadcast(this, 0, new Intent(DELIVERED), PendingIntent.FLAG_IMMUTABLE);

            // Create sent receiver
            BroadcastReceiver sentReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    // Common FCM check logic (executes for all cases)
                    int totalFCMReceived = sharedPreferences.getInt("TotalFCMReceived", 0);
                    Log.d(TAG, "Total FCM " + totalFCMReceived);

                    if (totalFCMReceived > 0) {
                        Log.d(TAG, "Total FCM " + totalFCMReceived + " - Starting Checking Server");
                        checkToServer();
                    } else {
                        Log.d(TAG, "Total FCM " + totalFCMReceived + " - No need to check server");
                    }

                    // Handle specific SMS status cases
                    int status = -1; // Initialize with a default/fallback value

                    switch (getResultCode()) {
                        case Activity.RESULT_OK:
                            status = 1;
                            Log.d("SMS_SEND", "SMS sent successfully via SIM " + simSlot);
                            break;

                        case SmsManager.RESULT_ERROR_GENERIC_FAILURE:
                            status = 3;
                            Log.d("SMS_SEND", "Generic failure");
                            break;

                        case SmsManager.RESULT_ERROR_NO_SERVICE:
                            status = 3;
                            Log.d("SMS_SEND", "No service");
                            break;

                        case SmsManager.RESULT_ERROR_NULL_PDU:
                            status = 3;
                            Log.d("SMS_SEND", "Null PDU");
                            break;

                        case SmsManager.RESULT_ERROR_RADIO_OFF:
                            status = 3;
                            Log.d("SMS_SEND", "Radio off");
                            break;
                    }

                    // Call API only if status is set
                    if (status != -1) {
                        UpdateSMSToServer(id, status);
                    }


                    // Self-unregister
                    try {
                        unregisterReceiver(this);
                        sentReceivers.remove(SENT);
                    } catch (IllegalArgumentException e) {
                        Log.w(TAG, "Receiver already unregistered", e);
                    }
                }
            };

            // Create delivered receiver
            BroadcastReceiver deliveredReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (getResultCode() == Activity.RESULT_OK) {
                        Log.d("SMS_SEND", "SMS delivered via SIM " + simSlot);
                    } else {
                        Log.d("SMS_SEND", "SMS delivery failed");
                    }
                    // Self-unregister
                    try {
                        unregisterReceiver(this);
                        deliveredReceivers.remove(DELIVERED);
                    } catch (IllegalArgumentException e) {
                        Log.w(TAG, "Receiver already unregistered", e);
                    }
                }
            };

            // Register and store receivers
            ContextCompat.registerReceiver(
                    this,
                    sentReceiver,
                    new IntentFilter(SENT),
                    ContextCompat.RECEIVER_NOT_EXPORTED
            );
            sentReceivers.put(SENT, sentReceiver);

            ContextCompat.registerReceiver(
                    this,
                    deliveredReceiver,
                    new IntentFilter(DELIVERED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
            );
            deliveredReceivers.put(DELIVERED, deliveredReceiver);

            // Send SMS
            smsManager.sendTextMessage(operatorNumber, null, messageBody, sentPI, deliveredPI);
        } else {
            Log.d("SMS_SEND", "No SIM found at slot: " + simSlot);
        }
    }

    private void unregisterSmsReceivers() {
        if (receiversRegistered) {
            try {
                if (sentReceiver != null) {
                    unregisterReceiver(sentReceiver);
                }
                if (deliveredReceiver != null) {
                    unregisterReceiver(deliveredReceiver);
                }
                receiversRegistered = false;
                Log.d(TAG, "SMS receivers unregistered");
            } catch (IllegalArgumentException e) {
                // Receiver was not registered
                Log.w(TAG, "Error unregistering receivers", e);
            }
        }
    }


    public void UpdateSMSToServer(int id, int status) {
        Log.e("UpdateSMSData", "id is " + id + " Status " + status);
        SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);
        // Retrieve values from SharedPreferences
        String BaseURL = sharedPreferences.getString("base_url", "");
        String API_KEY = sharedPreferences.getString("fatch_api_key", "");
        Log.e("sendingBaseURL", BaseURL + "api key " + API_KEY);

        try {
            // Construct the full URL with query parameters
            HttpUrl url = HttpUrl.parse(BaseURL + Constraints.UpdateSmsToServer)
                    .newBuilder()
                    .addQueryParameter("id", String.valueOf(id))
                    .addQueryParameter("status", String.valueOf(status))
                    .build();

            if (url == null) {
                Log.e("SMS_API_ERROR", "Failed to build URL");
                return;
            }

            // Build request matching your curl exactly
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer " + API_KEY)
                    .get()  // Using GET as per the cURL example
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e("SMS_API_ERROR", "Update failed for ID: " + id, e);
                    // You might want to implement retry logic here
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    try (Response responseBody = response) {
                        if (!response.isSuccessful()) {
                            Log.e("SMS_API_ERROR", "Update failed. HTTP Code: " + response.code());
                            return;
                        }

                        String responseString = response.body().string();
                        Log.d("SMS_API_RESPONSE", "Update response: " + responseString);

                        try {
                            JSONObject jsonResponse = new JSONObject(responseString);
                            boolean success = jsonResponse.optBoolean("success", false);

                            if (success) {
                                Log.d("SMS_API_SUCCESS", "Successfully updated SMS ID: " + id);
                            } else {
                                String error = jsonResponse.optString("error", "Unknown error");
                                Log.e("SMS_API_ERROR", "Update failed: " + error);
                            }
                        } catch (JSONException e) {
                            Log.e("SMS_API_ERROR", "Error parsing response", e);
                        }
                    }
                }
            });
        } catch (Exception e) {
            Log.e("SMS_API_ERROR", "Error in UpdateSMSToServer", e);
        }
    }

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        Log.d(TAG, "onNewToken() called with token: " + token);
    }


    @Override
    public void onDestroy() {
        super.onDestroy();
        // Clean up any remaining receivers
        for (BroadcastReceiver receiver : sentReceivers.values()) {
            try {
                unregisterReceiver(receiver);
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Error unregistering sent receiver", e);
            }
        }
        for (BroadcastReceiver receiver : deliveredReceivers.values()) {
            try {
                unregisterReceiver(receiver);
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Error unregistering delivered receiver", e);
            }
        }
        sentReceivers.clear();
        deliveredReceivers.clear();
    }
}