package com.example.secureroute.data.remote;

import com.example.secureroute.BuildConfig;
import com.example.secureroute.data.local.TokenManager;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {

    private ApiClient() {}

    public static ApiService create(TokenManager tokenManager) {
        OkHttpClient client = buildOkHttpClient(tokenManager, BuildConfig.DEBUG);
        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        return retrofit.create(ApiService.class);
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
