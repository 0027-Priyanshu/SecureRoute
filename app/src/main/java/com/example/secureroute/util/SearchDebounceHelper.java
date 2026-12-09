package com.example.secureroute.util;

import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;

import com.google.android.material.textfield.TextInputEditText;

public final class SearchDebounceHelper {

    public static final long DEFAULT_DELAY_MS = 300L;

    public interface OnQueryChangeListener {
        void onQueryChanged(String query);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final long delayMs;
    private final OnQueryChangeListener listener;
    private Runnable pendingTask;
    private String lastDelivered = "";

    private SearchDebounceHelper(long delayMs, OnQueryChangeListener listener) {
        this.delayMs = Math.max(0L, delayMs);
        this.listener = listener;
    }

    public static String normalizeQuery(CharSequence raw) {
        return raw == null ? "" : raw.toString().trim();
    }

    public static SearchDebounceHelper attach(
            TextInputEditText input,
            OnQueryChangeListener listener
    ) {
        return attach(input, DEFAULT_DELAY_MS, listener);
    }

    public static SearchDebounceHelper attach(
            TextInputEditText input,
            long delayMs,
            OnQueryChangeListener listener
    ) {
        SearchDebounceHelper helper = new SearchDebounceHelper(delayMs, listener);
        if (input == null || listener == null) {
            return helper;
        }

        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                helper.submitImmediate(normalizeQuery(v.getText()));
                return true;
            }
            return false;
        });

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                helper.schedule(normalizeQuery(s));
            }
        });

        return helper;
    }

    private void schedule(String nextQuery) {
        cancel();
        if (nextQuery.equals(lastDelivered)) {
            return;
        }
        pendingTask = () -> {
            pendingTask = null;
            if (!nextQuery.equals(lastDelivered)) {
                lastDelivered = nextQuery;
                listener.onQueryChanged(nextQuery);
            }
        };
        handler.postDelayed(pendingTask, delayMs);
    }

    private void submitImmediate(String query) {
        cancel();
        lastDelivered = query;
        listener.onQueryChanged(query);
    }

    public void cancel() {
        if (pendingTask != null) {
            handler.removeCallbacks(pendingTask);
            pendingTask = null;
        }
    }
}
