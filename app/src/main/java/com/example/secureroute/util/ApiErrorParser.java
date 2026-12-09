package com.example.secureroute.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

import okhttp3.ResponseBody;
import retrofit2.Response;

public final class ApiErrorParser {

    private ApiErrorParser() {}

    public static String fromResponse(Response<?> response) {
        if (response == null) {
            return "Unexpected empty server response.";
        }
        int code = response.code();
        String rawBody = null;
        try (ResponseBody err = response.errorBody()) {
            if (err != null) {
                rawBody = err.string();
            }
        } catch (IOException ignored) {
        }
        return parseErrorMessage(code, rawBody);
    }

    public static String parseErrorMessage(int code, String rawBody) {
        if (rawBody != null && !rawBody.trim().isEmpty()) {
            try {
                JsonElement element = JsonParser.parseString(rawBody);
                if (element.isJsonObject()) {
                    JsonObject obj = element.getAsJsonObject();
                    StringBuilder sb = new StringBuilder();
                    if (obj.has("error") && !obj.get("error").isJsonNull()) {
                        sb.append(obj.get("error").getAsString());
                    }
                    if (obj.has("details") && obj.get("details").isJsonArray()) {
                        JsonArray details = obj.getAsJsonArray("details");
                        if (details.size() > 0) {
                            if (sb.length() > 0) {
                                sb.append(": ");
                            }
                            sb.append(details.get(0).getAsString());
                        }
                    }
                    if (sb.length() > 0) {
                        return sb.toString();
                    }
                }
            } catch (Exception ignored) {
            }
        }

        if (code == 401) {
            return "Session expired or invalid credentials. Please sign in again.";
        }
        if (code == 403) {
            return "You do not have permission to perform this action.";
        }
        if (code == 404) {
            return "Requested record was not found.";
        }
        if (code == 409) {
            return "This action conflicts with the current state.";
        }
        if (code == 429) {
            return "Too many attempts. Please wait a minute before trying again.";
        }
        if (code >= 500) {
            return "Server error (" + code + "). Please try again shortly.";
        }
        return "Request failed (HTTP " + code + ").";
    }

    public static String fromThrowable(Throwable t) {
        if (t instanceof SocketTimeoutException) {
            return "Request timed out. Check that the backend server is running.";
        }
        if (t instanceof ConnectException || t instanceof UnknownHostException) {
            return "Unable to reach the SecureRoute server. Check network and backend status.";
        }
        return "Network error. Please verify connectivity and retry.";
    }
}
