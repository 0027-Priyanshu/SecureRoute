package com.example.secureroute.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.example.secureroute.R;
import com.example.secureroute.util.DateTimeHelper;

import java.util.List;

public final class TimelineRenderer {

    private TimelineRenderer() {}

    public enum StepState {
        COMPLETED,
        CURRENT,
        UPCOMING,
        TERMINAL_ERROR
    }

    public static final class Step {
        public final String title;
        public final String subtitle;
        public final String timestamp;
        public final StepState state;

        public Step(String title, String subtitle, String timestamp, StepState state) {
            this.title = title;
            this.subtitle = subtitle;
            this.timestamp = timestamp;
            this.state = state != null ? state : StepState.UPCOMING;
        }

        public Step(String title, String subtitle, String timestamp, boolean reached, boolean terminalError) {
            this(title, subtitle, timestamp, resolveStepState(reached, false, terminalError));
        }
    }

    public static StepState resolveStepState(boolean reached, boolean current, boolean terminalError) {
        if (terminalError) {
            return StepState.TERMINAL_ERROR;
        }
        if (current) {
            return StepState.CURRENT;
        }
        return reached ? StepState.COMPLETED : StepState.UPCOMING;
    }

    public static void render(LinearLayout container, List<Step> steps) {
        if (container == null || steps == null) {
            return;
        }
        container.removeAllViews();
        Context ctx = container.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;

        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            boolean isCurrent = step.state == StepState.CURRENT;
            boolean isError = step.state == StepState.TERMINAL_ERROR;
            boolean isCompleted = step.state == StepState.COMPLETED;

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            int rowPadH = isCurrent || isError ? (int) (10 * density) : (int) (2 * density);
            int rowPadV = isCurrent || isError ? (int) (8 * density) : (int) (4 * density);
            row.setPadding(rowPadH, rowPadV, rowPadH, rowPadV);

            if (isCurrent) {
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(ContextCompat.getColor(ctx, R.color.sr_secondary_container));
                bg.setCornerRadius(10 * density);
                bg.setStroke((int) (1 * density), ContextCompat.getColor(ctx, R.color.sr_primary_container));
                row.setBackground(bg);
            } else if (isError) {
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(ContextCompat.getColor(ctx, R.color.sr_danger_bg));
                bg.setCornerRadius(10 * density);
                row.setBackground(bg);
            }

            // Indicator column
            LinearLayout indicatorCol = new LinearLayout(ctx);
            indicatorCol.setOrientation(LinearLayout.VERTICAL);
            indicatorCol.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(
                    (int) (26 * density), LinearLayout.LayoutParams.WRAP_CONTENT
            );
            indicatorCol.setLayoutParams(colParams);

            View indicator = buildIndicator(ctx, density, step.state);
            indicatorCol.addView(indicator);

            if (i < steps.size() - 1) {
                View line = new View(ctx);
                LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                        (int) (2 * density), (int) (26 * density)
                );
                lineParams.topMargin = (int) (4 * density);
                line.setLayoutParams(lineParams);
                line.setBackgroundColor(ContextCompat.getColor(
                        ctx,
                        isCompleted ? R.color.sr_primary : R.color.sr_outline
                ));
                indicatorCol.addView(line);
            }

            // Text column
            LinearLayout textCol = new LinearLayout(ctx);
            textCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            );
            textParams.setMarginStart((int) (10 * density));
            textCol.setLayoutParams(textParams);

            LinearLayout headerRow = new LinearLayout(ctx);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView titleTv = new TextView(ctx);
            titleTv.setText(step.title);
            titleTv.setTextSize(isCurrent || isError ? 15f : 14f);
            LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            );
            titleTv.setLayoutParams(titleParams);

            if (isError) {
                titleTv.setTextColor(ContextCompat.getColor(ctx, R.color.sr_danger));
                titleTv.setTypeface(null, Typeface.BOLD);
            } else if (isCurrent) {
                titleTv.setTextColor(ContextCompat.getColor(ctx, R.color.sr_primary));
                titleTv.setTypeface(null, Typeface.BOLD);
            } else if (isCompleted) {
                titleTv.setTextColor(ContextCompat.getColor(ctx, R.color.sr_text_primary));
                titleTv.setTypeface(null, Typeface.BOLD);
            } else {
                titleTv.setTextColor(ContextCompat.getColor(ctx, R.color.sr_text_muted));
            }
            headerRow.addView(titleTv);

            if (isCurrent || isError) {
                TextView badge = new TextView(ctx);
                badge.setText(isError ? "Issue" : "Current");
                badge.setTextSize(10f);
                badge.setTypeface(null, Typeface.BOLD);
                badge.setPadding((int) (8 * density), (int) (2 * density), (int) (8 * density), (int) (2 * density));
                badge.setBackgroundResource(R.drawable.bg_status_pill);
                badge.setTextColor(ContextCompat.getColor(ctx, isError ? R.color.sr_danger : R.color.white));
                ViewCompat.setBackgroundTintList(
                        badge,
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, isError ? R.color.white : R.color.sr_primary))
                );
                headerRow.addView(badge);
            }

            textCol.addView(headerRow);

            if (step.subtitle != null && !step.subtitle.isEmpty()) {
                TextView subTv = new TextView(ctx);
                subTv.setText(step.subtitle);
                subTv.setTextSize(12f);
                subTv.setTextColor(ContextCompat.getColor(
                        ctx,
                        isError ? R.color.sr_danger : (isCurrent ? R.color.sr_text_primary : R.color.sr_text_muted)
                ));
                LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                );
                subParams.topMargin = (int) (2 * density);
                subTv.setLayoutParams(subParams);
                textCol.addView(subTv);
            }

            if (step.timestamp != null && !step.timestamp.isEmpty()) {
                TextView tsTv = new TextView(ctx);
                tsTv.setText(DateTimeHelper.formatFull(step.timestamp));
                tsTv.setTextSize(11f);
                tsTv.setTextColor(ContextCompat.getColor(ctx, R.color.sr_text_muted));
                LinearLayout.LayoutParams tsParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                );
                tsParams.topMargin = (int) (2 * density);
                tsTv.setLayoutParams(tsParams);
                textCol.addView(tsTv);
            }

            row.addView(indicatorCol);
            row.addView(textCol);

            if (i < steps.size() - 1) {
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                );
                rowParams.bottomMargin = (int) (4 * density);
                row.setLayoutParams(rowParams);
            }
            container.addView(row);
        }
    }

    private static View buildIndicator(Context ctx, float density, StepState state) {
        if (state == StepState.COMPLETED) {
            ImageView check = new ImageView(ctx);
            int size = (int) (18 * density);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.topMargin = (int) (2 * density);
            check.setLayoutParams(params);
            check.setPadding((int) (3 * density), (int) (3 * density), (int) (3 * density), (int) (3 * density));
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(ContextCompat.getColor(ctx, R.color.sr_primary));
            check.setBackground(circle);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(ContextCompat.getColor(ctx, R.color.white));
            return check;
        }

        View dot = new View(ctx);
        int size = state == StepState.CURRENT || state == StepState.TERMINAL_ERROR
                ? (int) (16 * density)
                : (int) (11 * density);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.topMargin = (int) (3 * density);
        dot.setLayoutParams(params);

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        if (state == StepState.TERMINAL_ERROR) {
            circle.setColor(ContextCompat.getColor(ctx, R.color.sr_danger));
        } else if (state == StepState.CURRENT) {
            circle.setColor(ContextCompat.getColor(ctx, R.color.sr_primary));
            circle.setStroke((int) (3 * density), ContextCompat.getColor(ctx, R.color.sr_primary_container));
        } else {
            circle.setColor(ContextCompat.getColor(ctx, R.color.sr_surface));
            circle.setStroke((int) (2 * density), ContextCompat.getColor(ctx, R.color.sr_outline));
        }
        dot.setBackground(circle);
        return dot;
    }
}
