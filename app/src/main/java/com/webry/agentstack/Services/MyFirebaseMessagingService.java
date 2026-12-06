package com.webry.agentstack.Services;

import android.util.Log;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class MyFirebaseMessagingService extends FirebaseMessagingService {

    private static final String TAG = "FirebaseChecker";

    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        // Check if the message contains a notification payload
        if (remoteMessage.getNotification() != null) {
            String notificationTitle = remoteMessage.getNotification().getTitle();
            String notificationBody = remoteMessage.getNotification().getBody();

            // Log the notification title and body
            Log.d(TAG, "Notification Title: " + notificationTitle);
            Log.d(TAG, "Notification Body: " + notificationBody);
        }

        // Check if the message contains data
        if (remoteMessage.getData().size() > 0) {
            // Log the data payload
            Log.d(TAG, "Data Payload: " + remoteMessage.getData());
        }
    }

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        // Log the new FCM token
        Log.d(TAG, "New FCM token: " + token);
    }
}
