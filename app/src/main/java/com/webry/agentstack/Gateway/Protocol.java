package com.webry.agentstack.Gateway;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The rules this phone and the server share: what is signed, and which text may be sent.
 * No Android classes here, so every rule can be tested on a computer.
 */
public final class Protocol {

    /** The only server a phone can be connected to with a founder's code. A fork changes this one line. */
    public static final String SERVER = "https://agenstack.space";
    public static final String PATH = "/api/gateway/v1/";

    private static final Pattern CODE = Pattern.compile("[A-HJ-NP-Z2-9]{8}");
    private static final Pattern JOB_ID = Pattern.compile("[A-Za-z0-9_]{1,60}");
    private static final Pattern NUMBER = Pattern.compile("\\+?[0-9]{6,15}");

    private Protocol() {
    }

    /** What the phone signs for each request. */
    public static byte[] request(String path, long time, String nonce, String body) {
        return ("AGENSTACK-GATEWAY-1\nPOST\n" + path + "\n" + time + "\n" + nonce + "\n" + sha256(body)).getBytes(StandardCharsets.UTF_8);
    }

    /** True when the server signed exactly this job. */
    public static boolean signedByServer(String payload, String signature, String serverKey) {
        try {
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(serverKey)));
            Signature check = Signature.getInstance("SHA256withECDSA");
            check.initVerify(key);
            check.update(("AGENSTACK-JOB-1\n" + payload).getBytes(StandardCharsets.UTF_8));
            return check.verify(Base64.getDecoder().decode(signature));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    /** The code in the panel's QR, or typed by hand, or null when it is neither. */
    public static String code(String scannedOrTyped) {
        if (scannedOrTyped == null) {
            return null;
        }
        String text = scannedOrTyped.trim();
        String start = SERVER + "/founder/gateway#code=";
        if (text.startsWith(start)) {
            text = text.substring(start.length());
        }
        text = text.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
        return CODE.matcher(text).matches() ? text : null;
    }

    /** The same six characters the panel shows for this phone, so the founder can compare. */
    public static String fingerprint(String publicKey) {
        String hex = hex(digest(Base64.getDecoder().decode(publicKey))).toUpperCase(Locale.ROOT);
        return hex.substring(0, 2) + " " + hex.substring(2, 4) + " " + hex.substring(4, 6);
    }

    /** For the phone's own list: enough to recognise a number, not the whole number. */
    public static String hidden(String number) {
        return number.length() < 7 ? "***" : number.substring(0, 3) + "*****" + number.substring(number.length() - 3);
    }

    public static String sha256(String text) {
        return hex(digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] digest(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] data) {
        StringBuilder out = new StringBuilder();
        for (byte b : data) {
            out.append(String.format(Locale.ROOT, "%02x", b));
        }
        return out.toString();
    }

    /** One text the server asks this phone to send. */
    public static final class Job {
        public final String id;
        public final String number;
        public final String text;
        public final int slot;
        public final long expires;
        /** Null when the text may be sent, or else the reason the server is told. */
        public final String refused;

        private Job(String id, String number, String text, int slot, long expires, String refused) {
            this.id = id;
            this.number = number;
            this.text = text;
            this.slot = slot;
            this.expires = expires;
            this.refused = refused;
        }

        /**
         * Checks a job before anything is done with it: signed by our server, for this phone, and still in time.
         * Returns null when it has no usable ID, because then there is nothing to report about.
         */
        public static Job read(String payload, String signature, String serverKey, String gateway, long now) {
            JSONObject in;
            try {
                in = new JSONObject(payload);
            } catch (JSONException e) {
                return null;
            }
            String id = in.optString("job");
            Matcher known = JOB_ID.matcher(id);
            if (!known.matches()) {
                return null;
            }
            String number = in.optString("to");
            String text = in.optString("text");
            String sim = in.optString("sim");
            long expires = in.optLong("expires");
            String refused = null;
            if (!signedByServer(payload, signature, serverKey) || !gateway.equals(in.optString("gateway"))) {
                refused = "bad_signature";
            } else if (expires <= now) {
                refused = "expired";
            } else if (!NUMBER.matcher(number).matches() || text.isEmpty() || !(sim.equals("sim1") || sim.equals("sim2"))) {
                refused = "other";
            }
            return new Job(id, number, text, sim.equals("sim2") ? 1 : 0, expires, refused);
        }
    }
}
