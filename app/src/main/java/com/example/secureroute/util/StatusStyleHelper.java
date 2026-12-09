package com.example.secureroute.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.example.secureroute.R;

public final class StatusStyleHelper {

    private StatusStyleHelper() {}

    public static final class StatusStyle {
        public final String label;
        public final int textColorRes;
        public final int bgColorRes;

        public StatusStyle(String label, int textColorRes, int bgColorRes) {
            this.label = label;
            this.textColorRes = textColorRes;
            this.bgColorRes = bgColorRes;
        }
    }

    public static StatusStyle resolve(String status) {
        if (status == null) {
            return new StatusStyle("Unknown", R.color.sr_neutral, R.color.sr_neutral_bg);
        }
        switch (status) {
            case "CREATED":
                return new StatusStyle("Created", R.color.sr_info, R.color.sr_info_bg);
            case "CONFIRMED":
                return new StatusStyle("Confirmed", R.color.sr_warning, R.color.sr_warning_bg);
            case "IN_DELIVERY":
                return new StatusStyle("In Delivery", R.color.sr_purple, R.color.sr_purple_bg);
            case "PENDING_ASSIGNMENT":
                return new StatusStyle("Pending Assignment", R.color.sr_warning, R.color.sr_warning_bg);
            case "ASSIGNED":
                return new StatusStyle("Assigned", R.color.sr_info, R.color.sr_info_bg);
            case "PICKED_UP":
                return new StatusStyle("Picked Up", R.color.sr_secondary, R.color.sr_secondary_container);
            case "IN_TRANSIT":
                return new StatusStyle("In Transit", R.color.sr_purple, R.color.sr_purple_bg);
            case "DELIVERED":
                return new StatusStyle("Delivered", R.color.sr_success, R.color.sr_success_bg);
            case "FAILED":
                return new StatusStyle("Failed", R.color.sr_danger, R.color.sr_danger_bg);
            case "CANCELLED":
                return new StatusStyle("Cancelled", R.color.sr_neutral, R.color.sr_neutral_bg);
            case "CUSTOMER":
                return new StatusStyle("Customer", R.color.sr_info, R.color.sr_info_bg);
            case "DISPATCHER":
                return new StatusStyle("Dispatcher", R.color.sr_warning, R.color.sr_warning_bg);
            case "DELIVERY_AGENT":
                return new StatusStyle("Delivery Agent", R.color.sr_purple, R.color.sr_purple_bg);
            case "ADMIN":
                return new StatusStyle("Admin", R.color.sr_primary, R.color.sr_primary_container);
            default:
                return new StatusStyle(status.replace('_', ' '), R.color.sr_neutral, R.color.sr_neutral_bg);
        }
    }

    public static void applyPill(TextView view, String status) {
        if (view == null) {
            return;
        }
        Context ctx = view.getContext();
        StatusStyle style = resolve(status);
        view.setText(style.label);
        view.setTextColor(ContextCompat.getColor(ctx, style.textColorRes));
        view.setBackgroundResource(R.drawable.bg_status_pill);
        ViewCompat.setBackgroundTintList(
                view,
                ColorStateList.valueOf(ContextCompat.getColor(ctx, style.bgColorRes))
        );
    }

    public static void applyActivePill(TextView view, boolean active) {
        if (view == null) {
            return;
        }
        Context ctx = view.getContext();
        int textColor = active ? R.color.sr_success : R.color.sr_danger;
        int bgColor = active ? R.color.sr_success_bg : R.color.sr_danger_bg;
        view.setText(active ? "Active" : "Disabled");
        view.setTextColor(ContextCompat.getColor(ctx, textColor));
        view.setBackgroundResource(R.drawable.bg_status_pill);
        ViewCompat.setBackgroundTintList(
                view,
                ColorStateList.valueOf(ContextCompat.getColor(ctx, bgColor))
        );
    }
}
