package com.webry.agentstack.Gateway;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.messaging.FirebaseMessaging;
import com.webry.agentstack.BuildConfig;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** What the app needs to know about the phone it runs on. */
public final class Phone {

    /** The only permissions needed to send. READ_PHONE_STATE is for finding the SIMs. */
    public static final String[] PERMISSIONS = {Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE};

    private Phone() {
    }

    public static boolean maySend(Context context) {
        for (String permission : PERMISSIONS) {
            if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    /** The SIM in this place (0 or 1), or null. */
    static SubscriptionInfo sim(Context context, int slot) {
        SubscriptionManager manager = context.getSystemService(SubscriptionManager.class);
        if (manager == null || !maySend(context)) {
            return null;
        }
        try {
            List<SubscriptionInfo> sims = manager.getActiveSubscriptionInfoList();
            if (sims != null) {
                for (SubscriptionInfo sim : sims) {
                    if (sim.getSimSlotIndex() == slot) {
                        return sim;
                    }
                }
            }
        } catch (SecurityException ignored) {
            // The permission was taken away a moment ago.
        }
        return null;
    }

    /** The operator's name, or null when there is no SIM in this place. */
    public static String operator(Context context, int slot) {
        SubscriptionInfo sim = sim(context, slot);
        if (sim == null) {
            return null;
        }
        String name = sim.getCarrierName() == null ? "" : sim.getCarrierName().toString().trim();
        return name.isEmpty() ? "SIM " + (slot + 1) : name.substring(0, Math.min(50, name.length()));
    }

    /** Asks Firebase for the push address, so it waits for the internet. */
    static JSONObject describe(Context context) throws IOException {
        String push;
        try {
            push = Tasks.await(FirebaseMessaging.getInstance().getToken(), 8, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } catch (Exception e) {
            throw new IOException(e);
        }
        try {
            String name = Build.MANUFACTURER + " " + Build.MODEL;
            return new JSONObject().put("name", name.substring(0, Math.min(100, name.length())))
                    .put("android", Build.VERSION.RELEASE).put("app", BuildConfig.VERSION_NAME).put("push", push)
                    .put("sim1", or(operator(context, 0))).put("sim2", or(operator(context, 1))).put("may_send", maySend(context));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object or(String text) {
        return text == null ? JSONObject.NULL : text;
    }
}
