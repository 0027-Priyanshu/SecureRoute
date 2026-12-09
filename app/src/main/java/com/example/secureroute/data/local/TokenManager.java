package com.example.secureroute.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class TokenManager {

    private static final String PREFS_NAME = "secureroute_secure_prefs";
    private static final String LEGACY_PREFS_NAME = "secureroute_prefs";
    private static final String KEY_ALIAS = "secureroute_session_aes_key";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String CIPHER_PREFIX = "ENC1:";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    private static final String KEY_TOKEN = "jwt_token";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_ROLE = "user_role";
    private static final String KEY_FULL_NAME = "user_full_name";

    private final SharedPreferences prefs;
    private final SecretKey secretKey;

    public TokenManager(Context context) {
        Context appContext = context.getApplicationContext();
        appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply();
        this.prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.secretKey = getOrCreateKey();
    }

    public void saveSession(String token, String userId, String email, String fullName, String role) {
        prefs.edit()
                .putString(KEY_TOKEN, encryptWithKey(secretKey, token))
                .putString(KEY_USER_ID, encryptWithKey(secretKey, userId))
                .putString(KEY_EMAIL, encryptWithKey(secretKey, email))
                .putString(KEY_FULL_NAME, encryptWithKey(secretKey, fullName))
                .putString(KEY_ROLE, encryptWithKey(secretKey, role))
                .apply();
    }

    public String getToken() {
        return readDecrypted(KEY_TOKEN);
    }

    public String getUserId() {
        return readDecrypted(KEY_USER_ID);
    }

    public String getEmail() {
        return readDecrypted(KEY_EMAIL);
    }

    public String getFullName() {
        return readDecrypted(KEY_FULL_NAME);
    }

    public String getRole() {
        return readDecrypted(KEY_ROLE);
    }

    public boolean isLoggedIn() {
        String token = getToken();
        return token != null && !token.isEmpty();
    }

    public void clear() {
        prefs.edit().clear().apply();
    }

    private String readDecrypted(String key) {
        String stored = prefs.getString(key, null);
        if (stored == null) {
            return null;
        }
        return decryptWithKey(secretKey, stored);
    }

    private static SecretKey getOrCreateKey() {
        try {
            KeyStore keyStore = KeyStore.getInstance(ANDROID_KEYSTORE);
            keyStore.load(null);
            if (keyStore.containsAlias(KEY_ALIAS)) {
                KeyStore.Entry entry = keyStore.getEntry(KEY_ALIAS, null);
                if (entry instanceof KeyStore.SecretKeyEntry) {
                    return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
                }
            }
            KeyGenerator keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
            )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build();
            keyGenerator.init(spec);
            return keyGenerator.generateKey();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize AndroidKeyStore key", e);
        }
    }

    public static String encryptWithKey(SecretKey key, String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            // AndroidKeyStore requires Keystore-generated IVs when randomized encryption is enabled.
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            if (iv == null || iv.length != GCM_IV_LENGTH) {
                throw new IllegalStateException("Unexpected GCM IV length");
            }
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
            return CIPHER_PREFIX + toHex(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failure", e);
        }
    }

    public static String decryptWithKey(SecretKey key, String encoded) {
        if (encoded == null || !encoded.startsWith(CIPHER_PREFIX)) {
            return null;
        }
        try {
            byte[] combined = fromHex(encoded.substring(CIPHER_PREFIX.length()));
            if (combined.length <= GCM_IV_LENGTH) {
                return null;
            }
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] ciphertext = new byte[combined.length - GCM_IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(combined, GCM_IV_LENGTH, ciphertext, 0, ciphertext.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(ciphertext);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static String toHex(byte[] bytes) {
        char[] hex = new char[bytes.length * 2];
        final char[] digits = "0123456789abcdef".toCharArray();
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hex[i * 2] = digits[v >>> 4];
            hex[i * 2 + 1] = digits[v & 0x0F];
        }
        return new String(hex);
    }

    private static byte[] fromHex(String s) {
        int len = s.length();
        if (len % 2 != 0) {
            throw new IllegalArgumentException("Invalid hex string");
        }
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(s.charAt(i), 16);
            int lo = Character.digit(s.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("Invalid hex character");
            }
            out[i / 2] = (byte) ((hi << 4) + lo);
        }
        return out;
    }
}
