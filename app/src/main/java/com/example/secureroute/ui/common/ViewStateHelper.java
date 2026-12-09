package com.example.secureroute.ui.common;

import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.example.secureroute.R;

public final class ViewStateHelper {

    private final View stateContainer;
    private final View loadingGroup;
    private final View messageGroup;
    private final TextView titleView;
    private final TextView subtitleView;
    private final Button retryButton;

    public ViewStateHelper(View root) {
        this.stateContainer = root.findViewById(R.id.state_container);
        this.loadingGroup = root.findViewById(R.id.state_loading_group);
        this.messageGroup = root.findViewById(R.id.state_message_group);
        this.titleView = root.findViewById(R.id.state_title);
        this.subtitleView = root.findViewById(R.id.state_subtitle);
        this.retryButton = root.findViewById(R.id.state_retry_button);
    }

    public void showLoading(String message) {
        if (stateContainer == null) {
            return;
        }
        stateContainer.setVisibility(View.VISIBLE);
        loadingGroup.setVisibility(View.VISIBLE);
        messageGroup.setVisibility(View.GONE);
        TextView loadingLabel = stateContainer.findViewById(R.id.state_loading_text);
        if (loadingLabel != null) {
            loadingLabel.setText(message != null ? message : "Loading...");
        }
    }

    public void showEmpty(String title, String subtitle) {
        if (stateContainer == null) {
            return;
        }
        stateContainer.setVisibility(View.VISIBLE);
        loadingGroup.setVisibility(View.GONE);
        messageGroup.setVisibility(View.VISIBLE);
        titleView.setText(title);
        subtitleView.setText(subtitle);
        retryButton.setVisibility(View.GONE);
    }

    public void showError(String message, Runnable onRetry) {
        if (stateContainer == null) {
            return;
        }
        stateContainer.setVisibility(View.VISIBLE);
        loadingGroup.setVisibility(View.GONE);
        messageGroup.setVisibility(View.VISIBLE);
        titleView.setText("Unable to Load Data");
        subtitleView.setText(message);
        if (onRetry != null) {
            retryButton.setVisibility(View.VISIBLE);
            retryButton.setOnClickListener(v -> onRetry.run());
        } else {
            retryButton.setVisibility(View.GONE);
        }
    }

    public void hide() {
        if (stateContainer != null) {
            stateContainer.setVisibility(View.GONE);
        }
    }
}
