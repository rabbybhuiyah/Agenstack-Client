package com.webry.agentstack.Gateway;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

/** This phone's own key. Android makes it and keeps it; the app can use it but can never read or copy it. */
final class PhoneKey {

    private static final String NAME = "agenstack-gateway";

    private PhoneKey() {
    }

    /** A new key for a new connection. The old one stops existing. Returns the public half. */
    static String create() throws GeneralSecurityException {
        KeyPairGenerator maker = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore");
        maker.initialize(new KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build());
        return Base64.getEncoder().encodeToString(maker.generateKeyPair().getPublic().getEncoded());
    }

    static String sign(byte[] text) throws GeneralSecurityException {
        PrivateKey key = (PrivateKey) store().getKey(NAME, null);
        if (key == null) {
            throw new GeneralSecurityException("no key");
        }
        Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(key);
        signature.update(text);
        return Base64.getEncoder().encodeToString(signature.sign());
    }

    static void delete() {
        try {
            store().deleteEntry(NAME);
        } catch (GeneralSecurityException ignored) {
            // Nothing is left to protect: the gateway ID that goes with it is removed too.
        }
    }

    private static KeyStore store() throws GeneralSecurityException {
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            return store;
        } catch (IOException e) {
            throw new GeneralSecurityException(e);
        }
    }
}
