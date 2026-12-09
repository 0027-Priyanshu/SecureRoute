package com.example.secureroute.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.secureroute.R;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.StatusStyleHelper;

import java.util.Objects;

public class DeliveryAdapter extends ListAdapter<DeliveryDto, DeliveryAdapter.ViewHolder> {

    public interface OnDeliveryClickListener {
        void onDeliveryClick(DeliveryDto delivery);
    }

    private final OnDeliveryClickListener clickListener;

    public DeliveryAdapter(OnDeliveryClickListener clickListener) {
        super(DIFF_CALLBACK);
        this.clickListener = clickListener;
    }

    private static final DiffUtil.ItemCallback<DeliveryDto> DIFF_CALLBACK = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull DeliveryDto oldItem, @NonNull DeliveryDto newItem) {
            return Objects.equals(oldItem.id, newItem.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull DeliveryDto oldItem, @NonNull DeliveryDto newItem) {
            return Objects.equals(oldItem.status, newItem.status)
                    && Objects.equals(oldItem.assignedAgentId, newItem.assignedAgentId)
                    && Objects.equals(oldItem.updatedAt, newItem.updatedAt);
        }
    };

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_delivery_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DeliveryDto d = getItem(position);
        holder.trackingCode.setText(d.trackingCode);
        StatusStyleHelper.applyPill(holder.statusPill, d.status);

        String pkg = d.packageDescription != null ? d.packageDescription + " • " : "";
        holder.recipientText.setText(pkg + d.recipientName);
        holder.addressText.setText("From: " + d.pickupAddress + "\nTo: " + d.deliveryAddress);

        StringBuilder meta = new StringBuilder();
        meta.append(d.assignedAgentName != null ? "Agent: " + d.assignedAgentName : "Unassigned");
        meta.append(" • ").append(DateTimeHelper.formatShort(d.updatedAt != null ? d.updatedAt : d.createdAt));
        if (d.failureReason != null && !d.failureReason.isEmpty()) {
            meta.append("\nReason: ").append(d.failureReason);
        } else if (d.proofOfDelivery != null && !d.proofOfDelivery.isEmpty()) {
            meta.append("\nProof: ").append(d.proofOfDelivery);
        }
        holder.agentMeta.setText(meta.toString());

        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) {
                clickListener.onDeliveryClick(d);
            }
        });
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView trackingCode;
        final TextView statusPill;
        final TextView recipientText;
        final TextView addressText;
        final TextView agentMeta;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            trackingCode = itemView.findViewById(R.id.delivery_tracking_code);
            statusPill = itemView.findViewById(R.id.delivery_status_pill);
            recipientText = itemView.findViewById(R.id.delivery_recipient_text);
            addressText = itemView.findViewById(R.id.delivery_address_text);
            agentMeta = itemView.findViewById(R.id.delivery_agent_meta);
        }
    }
}
