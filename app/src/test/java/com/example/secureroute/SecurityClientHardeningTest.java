package com.example.secureroute;

import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.remote.ApiClient;

import org.junit.Test;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SecurityClientHardeningTest {

    @Test
    public void aesGcmTokenEncryptionRoundTripAndTamperRejection() throws Exception {
        KeyGenerator gen = KeyGenerator.getInstance("AES");
        gen.init(256);
        SecretKey key = gen.generateKey();

        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJjdXN0b21lckBzZWN1cmVyb3V0ZS5sb2NhbCJ9.sig";
        String encrypted = TokenManager.encryptWithKey(key, jwt);

        assertTrue(encrypted.startsWith("ENC1:"));
        assertNotEquals(jwt, encrypted);
        assertFalse(encrypted.contains(jwt));
        assertEquals(jwt, TokenManager.decryptWithKey(key, encrypted));

        // Unencrypted legacy values and tampered ciphertext must be rejected
        assertNull(TokenManager.decryptWithKey(key, jwt));
        String tampered = encrypted.substring(0, encrypted.length() - 2) + "ff";
        assertNull(TokenManager.decryptWithKey(key, tampered));
    }

    @Test
    public void okHttpClientDisablesLoggingInReleaseAndUsesBasicInDebug() {
        OkHttpClient releaseClient = ApiClient.buildOkHttpClient(null, false);
        for (Interceptor interceptor : releaseClient.interceptors()) {
            assertFalse(
                    "Release OkHttpClient must not attach HttpLoggingInterceptor",
                    interceptor instanceof HttpLoggingInterceptor
            );
        }

        OkHttpClient debugClient = ApiClient.buildOkHttpClient(null, true);
        HttpLoggingInterceptor logging = null;
        for (Interceptor interceptor : debugClient.interceptors()) {
            if (interceptor instanceof HttpLoggingInterceptor) {
                logging = (HttpLoggingInterceptor) interceptor;
            }
        }
        assertEquals(HttpLoggingInterceptor.Level.BASIC, logging != null ? logging.getLevel() : null);
    }

    @Test
    public void buildConfigApiBaseUrlIsWellFormedWithTrailingSlash() {
        assertNotNull(BuildConfig.API_BASE_URL);
        assertTrue(BuildConfig.API_BASE_URL.endsWith("/"));
        assertTrue(
                BuildConfig.API_BASE_URL.startsWith("http://")
                        || BuildConfig.API_BASE_URL.startsWith("https://")
        );
    }

    @Test
    public void sessionExpiredStatusTriggersLogoutOnlyOn401() {
        assertTrue(MainActivity.isSessionExpiredStatus(401));
        assertFalse(MainActivity.isSessionExpiredStatus(403));
        assertFalse(MainActivity.isSessionExpiredStatus(500));
    }

    @Test
    public void apiBaseUrlResolvesForEmulatorPhysicalUsbAndReleaseBuilds() {
        assertEquals(
                "http://10.0.2.2:8080/",
                ApiClient.resolveBaseUrl("http://10.0.2.2:8080/", true, true)
        );
        assertEquals(
                "http://127.0.0.1:8080/",
                ApiClient.resolveBaseUrl("http://10.0.2.2:8080/", true, false)
        );
        assertEquals(
                "http://192.168.1.50:8080/",
                ApiClient.resolveBaseUrl("http://192.168.1.50:8080/", true, false)
        );
        assertEquals(
                "https://api.secureroute.example/",
                ApiClient.resolveBaseUrl("https://api.secureroute.example/", false, false)
        );
    }
}
