package com.webry.agentstack.Gateway;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Signed requests to the server. Runs on the calling thread, so never call it from the screen's thread. */
final class GatewayApi {

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .callTimeout(8, TimeUnit.SECONDS).followRedirects(false).build();

    private final GatewayStore store;

    GatewayApi(Context context) {
        store = GatewayStore.of(context);
    }

    static final class Answer {
        final int http;
        final JSONObject body;

        Answer(int http, JSONObject body) {
            this.http = http;
            this.body = body;
        }

        boolean ok() {
            return http >= 200 && http < 300;
        }

        String error() {
            return body.optString("error");
        }
    }

    /** Throws when the server could not be reached or this phone's key is gone. */
    Answer post(String path, JSONObject body) throws IOException, GeneralSecurityException {
        Answer answer = once(path, body.toString());
        // A phone with a wrong clock learned the right time from the answer. Only such a refusal is worth repeating.
        return answer.error().equals("old_request") ? once(path, body.toString()) : answer;
    }

    private Answer once(String path, String body) throws IOException, GeneralSecurityException {
        String full = Protocol.PATH + path;
        long time = System.currentTimeMillis() / 1000 + store.clock();
        byte[] random = new byte[18];
        new SecureRandom().nextBytes(random);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        Request request = new Request.Builder().url(Protocol.SERVER + full)
                .header("Accept", "application/json")
                .header("X-Agenstack-Gateway", store.id())
                .header("X-Agenstack-Time", String.valueOf(time))
                .header("X-Agenstack-Nonce", nonce)
                .header("X-Agenstack-Signature", PhoneKey.sign(Protocol.request(full, time, nonce, body)))
                .post(RequestBody.create(body.getBytes(StandardCharsets.UTF_8), MediaType.get("application/json")))
                .build();
        try (Response response = CLIENT.newCall(request).execute()) {
            Date date = response.headers().getDate("Date");
            if (date != null) {
                store.clock((date.getTime() - System.currentTimeMillis()) / 1000);
            }
            JSONObject in;
            try {
                in = new JSONObject(response.body().string());
            } catch (JSONException e) {
                in = new JSONObject();
            }
            return new Answer(response.code(), in);
        }
    }
}
