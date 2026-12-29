package com.webry.agentstack.Gateway;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Android says here whether the SIM sent a text, and later whether the operator delivered it. */
public final class SmsResultReceiver extends BroadcastReceiver {

    private static final ExecutorService TELL = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(Context context, Intent intent) {
        List<String> path = intent.getData() == null ? null : intent.getData().getPathSegments();
        if (path == null || path.size() != 3) {
            return;
        }
        String kind = path.get(2);
        String result = kind.equals("sent") ? sent(getResultCode()) : delivered(intent) ? "ok" : "no";
        GatewayStore.of(context).part(path.get(0), Integer.parseInt(path.get(1)), kind, result);
        // The result is safe on the phone now. Android gives a receiver about ten seconds, so telling the server gets
        // eight; whatever is left after that is done by the worker.
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        Future<Boolean> work = TELL.submit(() -> Gateway.work(app, false));
        new Thread(() -> {
            boolean done = false;
            try {
                done = work.get(8, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // Too slow. The report is still saved.
            }
            if (!done) {
                GatewayWorker.soon(app);
            }
            pending.finish();
        }).start();
    }

    /** "ok", or the reason the server is told. */
    static String sent(int code) {
        switch (code) {
            case Activity.RESULT_OK:
                return "ok";
            case SmsManager.RESULT_ERROR_NO_SERVICE:
                return "no_service";
            case SmsManager.RESULT_ERROR_RADIO_OFF:
            case SmsManager.RESULT_RADIO_NOT_AVAILABLE:
                return "radio_off";
            case SmsManager.RESULT_ERROR_LIMIT_EXCEEDED:
                return "limit";
            default:
                return "other";
        }
    }

    /** Android also answers here when delivery failed, so only the operator's own report counts: 0 is "received". */
    private static boolean delivered(Intent intent) {
        byte[] report = intent.getByteArrayExtra("pdu");
        if (report == null) {
            return false;
        }
        try {
            SmsMessage message = SmsMessage.createFromPdu(report, intent.getStringExtra("format"));
            return message != null && message.isStatusReportMessage() && message.getStatus() == 0;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
