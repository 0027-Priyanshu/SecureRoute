package com.example.secureroute.data.remote;

import android.os.Build;

import com.example.secureroute.BuildConfig;
import com.example.secureroute.data.local.TokenManager;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {

    private static final String DEFAULT_EMULATOR_URL = "http://10.0.2.2:8080/";
    private static final String PHYSICAL_USB_TUNNEL_URL = "http://127.0.0.1:8080/";

    private ApiClient() {}

    public static ApiService create(TokenManager tokenManager) {
        OkHttpClient client = buildOkHttpClient(tokenManager, BuildConfig.DEBUG);
        String baseUrl = resolveBaseUrl(BuildConfig.API_BASE_URL, BuildConfig.DEBUG, isRunningOnEmulator());
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        return retrofit.create(ApiService.class);
    }

    public static String resolveBaseUrl(String configuredUrl, boolean debugBuild, boolean runningOnEmulator) {
        if (!debugBuild) {
            return configuredUrl;
        }
        if (DEFAULT_EMULATOR_URL.equals(configuredUrl) && !runningOnEmulator) {
            return PHYSICAL_USB_TUNNEL_URL;
        }
        return configuredUrl;
    }

    public static boolean isRunningOnEmulator() {
        String fingerprint = safe(Build.FINGERPRINT);
        String model = safe(Build.MODEL);
        String manufacturer = safe(Build.MANUFACTURER);
        String brand = safe(Build.BRAND);
        String device = safe(Build.DEVICE);
        String product = safe(Build.PRODUCT);
        String hardware = safe(Build.HARDWARE);

        return fingerprint.startsWith("generic")
                || fingerprint.startsWith("unknown")
                || model.contains("google_sdk")
                || model.contains("Emulator")
                || model.contains("Android SDK built for")
                || manufacturer.contains("Genymotion")
                || (brand.startsWith("generic") && device.startsWith("generic"))
                || "google_sdk".equals(product)
                || product.contains("sdk_gphone")
                || hardware.contains("ranchu")
                || hardware.contains("goldfish");
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }

    public static OkHttpClient buildOkHttpClient(TokenManager tokenManager, boolean debugBuild) {
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    Request original = chain.request();
                    String token = tokenManager != null ? tokenManager.getToken() : null;
                    if (token == null || token.isEmpty()) {
                        return chain.proceed(original);
                    }
                    Request authorized = original.newBuilder()
                            .header("Authorization", "Bearer " + token)
                            .build();
                    return chain.proceed(authorized);
                });

        if (debugBuild) {
            HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
            logging.setLevel(HttpLoggingInterceptor.Level.BASIC);
            logging.redactHeader("Authorization");
            logging.redactHeader("Cookie");
            builder.addInterceptor(logging);
        }

        return builder.build();
    }
}
