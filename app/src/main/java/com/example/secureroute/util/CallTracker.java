package com.example.secureroute.util;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class CallTracker {

    private final Set<Call<?>> activeCalls = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private volatile boolean disposed = false;

    public interface ResultHandler<T> {
        void onResult(Response<T> response);
        void onFailure(Throwable t);
    }

    public <T> void enqueue(Call<T> call, ResultHandler<T> handler) {
        if (disposed || call == null) {
            return;
        }
        activeCalls.add(call);
        call.enqueue(new Callback<T>() {
            @Override
            public void onResponse(Call<T> c, Response<T> response) {
                activeCalls.remove(c);
                if (disposed || c.isCanceled()) {
                    return;
                }
                handler.onResult(response);
            }

            @Override
            public void onFailure(Call<T> c, Throwable t) {
                activeCalls.remove(c);
                if (disposed || c.isCanceled()) {
                    return;
                }
                handler.onFailure(t);
            }
        });
    }

    public void cancelAll() {
        for (Call<?> call : activeCalls) {
            try {
                call.cancel();
            } catch (Exception ignored) {
            }
        }
        activeCalls.clear();
    }

    public void dispose() {
        disposed = true;
        cancelAll();
    }

    public void reset() {
        disposed = false;
    }
}
