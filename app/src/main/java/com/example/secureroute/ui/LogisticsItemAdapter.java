package com.example.secureroute.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.secureroute.R;

import java.util.ArrayList;
import java.util.List;

public class LogisticsItemAdapter extends RecyclerView.Adapter<LogisticsItemAdapter.ViewHolder> {

    public static class CardItem {
        public final String id;
        public final String title;
        public final String subtitle;
        public final String actionLabel;
        public final Runnable onAction;

        public CardItem(String id, String title, String subtitle, String actionLabel, Runnable onAction) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.actionLabel = actionLabel;
            this.onAction = onAction;
        }
    }

    private final List<CardItem> items = new ArrayList<>();

    public void submitList(List<CardItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_logistics_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CardItem item = items.get(position);
        holder.title.setText(item.title);
        holder.subtitle.setText(item.subtitle);
        if (item.actionLabel != null && item.onAction != null) {
            holder.actionButton.setVisibility(View.VISIBLE);
            holder.actionButton.setText(item.actionLabel);
            holder.actionButton.setOnClickListener(v -> item.onAction.run());
        } else {
            holder.actionButton.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;
        final Button actionButton;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.card_title);
            subtitle = itemView.findViewById(R.id.card_subtitle);
            actionButton = itemView.findViewById(R.id.card_action_button);
        }
    }
}
