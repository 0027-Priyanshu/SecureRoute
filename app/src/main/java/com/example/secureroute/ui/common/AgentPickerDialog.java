package com.example.secureroute.ui.common;

import android.app.Activity;
import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.secureroute.data.model.DeliveryModels.AgentOptionDto;
import com.example.secureroute.data.remote.ApiService;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.List;

import retrofit2.Response;

public final class AgentPickerDialog {

    public interface OnAgentSelectedListener {
        void onAgentSelected(AgentOptionDto agent);
    }

    private AgentPickerDialog() {}

    public static void show(
            Context context,
            ApiService apiService,
            CallTracker callTracker,
            String title,
            Runnable onUnauthorized,
            OnAgentSelectedListener listener
    ) {
        show(context, apiService, callTracker, title, onUnauthorized, listener, null);
    }

    public static void show(
            Context context,
            ApiService apiService,
            CallTracker callTracker,
            String title,
            Runnable onUnauthorized,
            OnAgentSelectedListener listener,
            Runnable onDismissWithoutSelection
    ) {
        if (!isContextUsable(context)) {
            if (onDismissWithoutSelection != null) {
                onDismissWithoutSelection.run();
            }
            return;
        }

        AlertDialog loadingDialog = buildLoadingDialog(context, title);
        loadingDialog.show();

        callTracker.enqueue(apiService.listAvailableAgents(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<List<AgentOptionDto>> response) {
                safeDismiss(loadingDialog);
                if (!isContextUsable(context)) {
                    if (onDismissWithoutSelection != null) {
                        onDismissWithoutSelection.run();
                    }
                    return;
                }
                if (response.code() == 401) {
                    if (onUnauthorized != null) {
                        onUnauthorized.run();
                    }
                    return;
                }
                if (!response.isSuccessful() || response.body() == null) {
                    Toast.makeText(context, ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                    if (onDismissWithoutSelection != null) {
                        onDismissWithoutSelection.run();
                    }
                    return;
                }
                List<AgentOptionDto> agents = response.body();
                if (agents.isEmpty()) {
                    new MaterialAlertDialogBuilder(context)
                            .setTitle(title)
                            .setMessage("No active delivery agents are currently available.")
                            .setPositiveButton("OK", null)
                            .setOnDismissListener(d -> {
                                if (onDismissWithoutSelection != null) {
                                    onDismissWithoutSelection.run();
                                }
                            })
                            .show();
                    return;
                }
                CharSequence[] labels = new CharSequence[agents.size()];
                for (int i = 0; i < agents.size(); i++) {
                    AgentOptionDto a = agents.get(i);
                    labels[i] = formatAgentLabel(a);
                }
                final boolean[] selected = {false};
                new MaterialAlertDialogBuilder(context)
                        .setTitle(title)
                        .setItems(labels, (dialog, which) -> {
                            if (listener != null && which >= 0 && which < agents.size()) {
                                selected[0] = true;
                                listener.onAgentSelected(agents.get(which));
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .setOnDismissListener(d -> {
                            if (!selected[0] && onDismissWithoutSelection != null) {
                                onDismissWithoutSelection.run();
                            }
                        })
                        .show();
            }

            @Override
            public void onFailure(Throwable t) {
                safeDismiss(loadingDialog);
                if (isContextUsable(context)) {
                    Toast.makeText(context, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                }
                if (onDismissWithoutSelection != null) {
                    onDismissWithoutSelection.run();
                }
            }
        });
    }

    public static String formatAgentLabel(AgentOptionDto a) {
        String activeWord = a.activeDeliveryCount == 1 ? "active delivery" : "active deliveries";
        return a.fullName + " (" + a.activeDeliveryCount + " " + activeWord + ")\n" + a.email;
    }

    private static AlertDialog buildLoadingDialog(Context context, String title) {
        float density = context.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, (int) (12 * density), pad, pad);

        TextView msg = new TextView(context);
        msg.setText("Loading available delivery agents...");
        msg.setTextSize(14f);
        container.addView(msg);

        LinearProgressIndicator progress = new LinearProgressIndicator(context);
        progress.setIndeterminate(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = (int) (14 * density);
        progress.setLayoutParams(lp);
        container.addView(progress);

        return new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(container)
                .setCancelable(false)
                .create();
    }

    private static void safeDismiss(AlertDialog dialog) {
        try {
            if (dialog != null && dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    private static boolean isContextUsable(Context context) {
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            return !activity.isFinishing() && !activity.isDestroyed();
        }
        return context != null;
    }
}
