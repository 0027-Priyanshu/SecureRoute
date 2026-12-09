package com.example.secureroute.ui.common;

import android.content.Context;
import android.widget.Toast;

import com.example.secureroute.data.model.DeliveryModels.AgentOptionDto;
import com.example.secureroute.data.remote.ApiService;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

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
        callTracker.enqueue(apiService.listAvailableAgents(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<List<AgentOptionDto>> response) {
                if (response.code() == 401) {
                    if (onUnauthorized != null) {
                        onUnauthorized.run();
                    }
                    return;
                }
                if (!response.isSuccessful() || response.body() == null) {
                    Toast.makeText(context, ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                    return;
                }
                List<AgentOptionDto> agents = response.body();
                if (agents.isEmpty()) {
                    new MaterialAlertDialogBuilder(context)
                            .setTitle(title)
                            .setMessage("No active delivery agents are currently available.")
                            .setPositiveButton("OK", null)
                            .show();
                    return;
                }
                CharSequence[] labels = new CharSequence[agents.size()];
                for (int i = 0; i < agents.size(); i++) {
                    AgentOptionDto a = agents.get(i);
                    labels[i] = a.fullName + " (" + a.activeDeliveryCount + " active)\n" + a.email;
                }
                new MaterialAlertDialogBuilder(context)
                        .setTitle(title)
                        .setItems(labels, (dialog, which) -> {
                            if (listener != null && which >= 0 && which < agents.size()) {
                                listener.onAgentSelected(agents.get(which));
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }

            @Override
            public void onFailure(Throwable t) {
                Toast.makeText(context, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
            }
        });
    }
}
