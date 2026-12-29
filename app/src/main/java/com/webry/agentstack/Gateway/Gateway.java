package com.webry.agentstack.Gateway;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;

/** Connecting this phone to a founder's account, and its work afterwards. One thing at a time. */
public final class Gateway {

    private static final int MOST_AT_ONCE = 20;

    private Gateway() {
    }

    /** Uses a one-time code. Returns null when connected, or else a word for what went wrong. Not on the screen's thread. */
    public static synchronized String connect(Context context, String code) {
        if (!Phone.maySend(context)) {
            return "no_permission";
        }
        if (Phone.operator(context, 0) == null && Phone.operator(context, 1) == null) {
            return "no_sim";
        }
        GatewayStore store = GatewayStore.of(context);
        try {
            JSONObject body = Phone.describe(context);
            store.forget();
            String key = PhoneKey.create();
            GatewayApi.Answer answer = new GatewayApi(context).post("enroll", body.put("code", code).put("public_key", key));
            if (!answer.ok()) {
                PhoneKey.delete();
                return answer.http == 429 ? "too_many" : answer.error().isEmpty() ? "server" : answer.error();
            }
            store.connect(answer.body.getString("gateway"), answer.body.getString("server_key"), answer.body.optString("account"),
                    Protocol.fingerprint(key), answer.body.optString("state"));
            GatewayWorker.hourly(context);
            return null;
        } catch (IOException e) {
            return "offline";
        } catch (GeneralSecurityException | JSONException e) {
            return "server";
        }
    }

    /** Ends the connection on this phone. The panel must remove it too. */
    public static synchronized void disconnect(Context context) {
        GatewayStore.of(context).forget();
        PhoneKey.delete();
        GatewayWorker.stop(context);
    }

    /**
     * Tells the server what is still untold and sends every text that waits. Returns false when something is left
     * to try again. Not on the screen's thread.
     */
    public static synchronized boolean work(Context context, boolean describe) {
        GatewayStore store = GatewayStore.of(context);
        if (!store.connected()) {
            return true;
        }
        GatewayApi api = new GatewayApi(context);
        try {
            if (!report(context, api, store)) {
                return false;
            }
            if (describe) {
                GatewayApi.Answer answer = api.post("heartbeat", Phone.describe(context));
                if (removed(context, answer)) {
                    return true;
                }
            }
            for (int i = 0; i < MOST_AT_ONCE; i++) {
                GatewayApi.Answer answer = api.post("jobs/next", new JSONObject());
                if (removed(context, answer)) {
                    return true;
                }
                if (!answer.ok()) {
                    return false;
                }
                store.seen(answer.body.optString("state", store.state()));
                JSONObject job = answer.body.optJSONObject("job");
                if (job == null) {
                    break;
                }
                handle(context, store, job);
            }
            return report(context, api, store);
        } catch (IOException | GeneralSecurityException e) {
            return false;
        }
    }

    private static void handle(Context context, GatewayStore store, JSONObject in) {
        Protocol.Job job = Protocol.Job.read(in.optString("payload"), in.optString("signature"), store.serverKey(), store.id(),
                System.currentTimeMillis() / 1000 + store.clock());
        if (job == null) {
            return;
        }
        SmsManager sms = null;
        ArrayList<String> parts = new ArrayList<>();
        String problem = job.refused;
        if (problem == null && !Phone.maySend(context)) {
            problem = "no_permission";
        }
        if (problem == null) {
            SubscriptionInfo sim = Phone.sim(context, job.slot);
            if (sim == null) {
                problem = "no_sim";
            } else {
                sms = manager(context, sim.getSubscriptionId());
                parts = sms.divideMessage(job.text);
            }
        }
        // From here this text can never be sent a second time, whatever happens to the app.
        if (!store.begin(job.id, job.number, Math.max(1, parts.size()))) {
            return;
        }
        if (problem != null) {
            store.step(job.id, "failed", problem);
            return;
        }
        store.step(job.id, "accepted", null);
        ArrayList<PendingIntent> sent = new ArrayList<>();
        ArrayList<PendingIntent> delivered = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            sent.add(answer(context, job.id, i, "sent"));
            delivered.add(answer(context, job.id, i, "delivered"));
        }
        try {
            sms.sendMultipartTextMessage(job.number, null, parts, sent, delivered);
        } catch (SecurityException e) {
            store.step(job.id, "failed", "no_permission");
        } catch (RuntimeException e) {
            store.step(job.id, "failed", "other");
        }
    }

    private static SmsManager manager(Context context, int subscription) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? context.getSystemService(SmsManager.class).createForSubscriptionId(subscription)
                : SmsManager.getSmsManagerForSubscriptionId(subscription);
    }

    /** Where Android brings the result. It works even when the app was closed in the meantime. */
    private static PendingIntent answer(Context context, String job, int part, String kind) {
        Intent intent = new Intent(context, SmsResultReceiver.class)
                .setData(Uri.parse("agenstack://job/" + job + "/" + part + "/" + kind));
        // Android adds the operator's delivery report to the intent, so that one must be changeable. Only this app receives it.
        int change = kind.equals("sent") ? PendingIntent.FLAG_IMMUTABLE : Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0;
        return PendingIntent.getBroadcast(context, 0, intent, change | PendingIntent.FLAG_ONE_SHOT);
    }

    /** Oldest first. A report is dropped only when the server has it or says it will never want it. */
    private static boolean report(Context context, GatewayApi api, GatewayStore store) throws IOException, GeneralSecurityException {
        for (GatewayStore.Report r : store.reports()) {
            GatewayApi.Answer answer;
            try {
                answer = api.post("jobs/" + r.job + "/report", new JSONObject().put("step", r.step).put("reason", r.reason));
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
            if (removed(context, answer)) {
                return true;
            }
            if (!answer.ok() && answer.http != 404 && answer.http != 422) {
                return false;
            }
            store.reported(r.id);
        }
        return true;
    }

    /** The founder or Agenstack removed this phone. */
    private static boolean removed(Context context, GatewayApi.Answer answer) {
        if (answer.http == 410) {
            disconnect(context);
            return true;
        }
        return false;
    }
}
