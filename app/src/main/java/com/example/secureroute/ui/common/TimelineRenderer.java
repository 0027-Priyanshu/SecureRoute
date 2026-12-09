package com.example.secureroute.ui.common;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.secureroute.R;
import com.example.secureroute.util.DateTimeHelper;

import java.util.List;

public final class TimelineRenderer {

    private TimelineRenderer() {}

    public static final class Step {
        public final String title;
        public final String subtitle;
        public final String timestamp;
        public final boolean reached;
        public final boolean terminalError;

        public Step(String title, String subtitle, String timestamp, boolean reached, boolean terminalError) {
            this.title = title;
            this.subtitle = subtitle;
            this.timestamp = timestamp;
            this.reached = reached;
            this.terminalError = terminalError;
        }
    }

    public static void render(LinearLayout container, List<Step> steps) {
        if (container == null) {
            return;
        }
        container.removeAllViews();
        Context ctx = container.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;

        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, (int) (4 * density), 0, (int) (8 * density));

            // Indicator column
            LinearLayout indicatorCol = new LinearLayout(ctx);
            indicatorCol.setOrientation(LinearLayout.VERTICAL);
            indicatorCol.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(
                    (int) (24 * density), LinearLayout.LayoutParams.WRAP_CONTENT
            );
            indicatorCol.setLayoutParams(colParams);

            View dot = new View(ctx);
            int dotSize = (int) (12 * density);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dotSize, dotSize);
            dotParams.topMargin = (int) (4 * density);
            dot.setLayoutParams(dotParams);
            dot.setBackgroundResource(R.drawable.bg_status_pill);
            int dotColor;
            if (step.terminalError) {
                dotColor = R.color.sr_danger;
            } else if (step.reached) {
                dotColor = R.color.sr_primary;
            } else {
                dotColor = R.color.sr_outline;
            }
            dot.getBackground().mutate().setTint(ContextCompat.getColor(ctx, dotColor));
            indicatorCol.addView(dot);

            if (i < steps.size() - 1) {
                View line = new View(ctx);
                LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                        (int) (2 * density), (int) (26 * density)
                );
                lineParams.topMargin = (int) (3 * density);
                line.setLayoutParams(lineParams);
                line.setBackgroundColor(ContextCompat.getColor(
                        ctx,
                        step.reached ? R.color.sr_primary_container : R.color.sr_outline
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

            TextView titleTv = new TextView(ctx);
            titleTv.setText(step.title);
            titleTv.setTextSize(14f);
            titleTv.setTextColor(ContextCompat.getColor(
                    ctx,
                    step.terminalError ? R.color.sr_danger : (step.reached ? R.color.sr_text_primary : R.color.sr_text_muted)
            ));
            if (step.reached) {
                titleTv.setTypeface(null, android.graphics.Typeface.BOLD);
            }
            textCol.addView(titleTv);

            if (step.subtitle != null && !step.subtitle.isEmpty()) {
                TextView subTv = new TextView(ctx);
                subTv.setText(step.subtitle);
                subTv.setTextSize(12f);
                subTv.setTextColor(ContextCompat.getColor(ctx, R.color.sr_text_muted));
                textCol.addView(subTv);
            }

            if (step.timestamp != null && !step.timestamp.isEmpty()) {
                TextView tsTv = new TextView(ctx);
                tsTv.setText(DateTimeHelper.formatFull(step.timestamp));
                tsTv.setTextSize(11f);
                tsTv.setTextColor(ContextCompat.getColor(ctx, R.color.sr_text_muted));
                textCol.addView(tsTv);
            }

            row.addView(indicatorCol);
            row.addView(textCol);
            container.addView(row);
        }
    }
}
