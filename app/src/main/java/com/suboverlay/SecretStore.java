package com.suboverlay;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Zero-dependency AndroidKeyStore AES-256-GCM wrapper for storing AI API keys and media platform tokens
 * encrypted at rest inside SharedPreferences, with transparent migration from legacy plaintext values.
 */
final class SecretStore {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "suboverlay_secrets_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String PREFIX = "enc:v1:";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;

    private static final java.util.concurrent.ConcurrentHashMap<String, String> CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private SecretStore() {}

    /** Fast non-cryptographic check whether a secret is stored (safe to call on the UI thread). */
    static boolean hasValue(SharedPreferences prefs, String prefKey) {
        String raw = prefs.getString(prefKey, "");
        return raw != null && !raw.isEmpty();
    }

    static String get(SharedPreferences prefs, String prefKey) {
        String raw = prefs.getString(prefKey, "");
        if (raw == null || raw.isEmpty()) return "";
        if (!raw.startsWith(PREFIX)) {
            // Transparently migrate legacy plaintext secret into encrypted storage on Android.
            String enc = encrypt(raw);
            if (enc != null) {
                CACHE.put(enc, raw);
                prefs.edit().putString(prefKey, enc).apply();
            }
            return raw;
        }
        String cached = CACHE.get(raw);
        if (cached != null) return cached;
        String plain = decrypt(raw);
        if (plain != null) {
            CACHE.put(raw, plain);
            return plain;
        }
        return "";
    }

    static void put(SharedPreferences prefs, String prefKey, String value) {
        SharedPreferences.Editor e = prefs.edit();
        put(e, prefKey, value);
        e.apply();
    }

    static void put(SharedPreferences.Editor editor, String prefKey, String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            editor.remove(prefKey);
            return;
        }
        String enc = encrypt(trimmed);
        if (enc != null) {
            CACHE.put(enc, trimmed);
            editor.putString(prefKey, enc);
        } else {
            editor.putString(prefKey, trimmed);
        }
    }

    private static SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        KeyStore.Entry entry = ks.getEntry(ALIAS, null);
        if (entry instanceof KeyStore.SecretKeyEntry) {
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        gen.init(new KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return gen.generateKey();
    }

    private static String encrypt(String plaintext) {
        try {
            SecretKey key = getOrCreateKey();
            Cipher c = Cipher.getInstance(TRANSFORMATION);
            c.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ct, 0, combined, iv.length, ct.length);
            return PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP);
        } catch (Throwable ignored) {
            // JVM unit tests or devices without KeyStore fall back gracefully.
            return null;
        }
    }

    private static String decrypt(String encoded) {
        try {
            byte[] combined = Base64.decode(encoded.substring(PREFIX.length()), Base64.NO_WRAP);
            if (combined.length <= IV_LEN) return null;
            SecretKey key = getOrCreateKey();
            Cipher c = Cipher.getInstance(TRANSFORMATION);
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, combined, 0, IV_LEN));
            byte[] plain = c.doFinal(combined, IV_LEN, combined.length - IV_LEN);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
