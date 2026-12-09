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
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.button.MaterialButton;

import java.util.Objects;

public class OrderAdapter extends ListAdapter<OrderDto, OrderAdapter.ViewHolder> {

    public interface OnOrderClickListener {
        void onOrderClick(OrderDto order);
    }

    public interface OnInlineActionListener {
        void onInlineAction(OrderDto order);
    }

    private final OnOrderClickListener clickListener;
    private final String inlineActionLabel;
    private final OnInlineActionListener inlineActionListener;

    public OrderAdapter(OnOrderClickListener clickListener) {
        this(clickListener, null, null);
    }

    public OrderAdapter(
            OnOrderClickListener clickListener,
            String inlineActionLabel,
            OnInlineActionListener inlineActionListener
    ) {
        super(DIFF_CALLBACK);
        this.clickListener = clickListener;
        this.inlineActionLabel = inlineActionLabel;
        this.inlineActionListener = inlineActionListener;
    }

    private static final DiffUtil.ItemCallback<OrderDto> DIFF_CALLBACK = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull OrderDto oldItem, @NonNull OrderDto newItem) {
            return Objects.equals(oldItem.id, newItem.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull OrderDto oldItem, @NonNull OrderDto newItem) {
            String oldDeliv = oldItem.delivery != null ? oldItem.delivery.status + ":" + oldItem.delivery.assignedAgentName : "";
            String newDeliv = newItem.delivery != null ? newItem.delivery.status + ":" + newItem.delivery.assignedAgentName : "";
            return Objects.equals(oldItem.status, newItem.status)
                    && Objects.equals(oldItem.updatedAt, newItem.updatedAt)
                    && Objects.equals(oldItem.deliveryAddress, newItem.deliveryAddress)
                    && Objects.equals(oldItem.packageDescription, newItem.packageDescription)
                    && Objects.equals(oldDeliv, newDeliv);
        }
    };

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_order_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        OrderDto order = getItem(position);
        holder.trackingCode.setText(order.trackingCode);
        StatusStyleHelper.applyPill(holder.statusPill, order.status);

        String weightStr = order.weightKg != null ? " • " + order.weightKg.stripTrailingZeros().toPlainString() + " kg" : "";
        holder.packageDesc.setText(order.packageDescription + weightStr);
        holder.routeText.setText("To: " + order.deliveryAddress + " (" + order.recipientName + ")");

        StringBuilder meta = new StringBuilder();
        meta.append(DateTimeHelper.formatShort(order.createdAt));
        if (order.delivery != null) {
            meta.append(" • ").append(StatusStyleHelper.resolve(order.delivery.status).label);
            if (order.delivery.assignedAgentName != null) {
                meta.append(" (").append(order.delivery.assignedAgentName).append(")");
            }
        }
        holder.metaText.setText(meta.toString());

        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) {
                clickListener.onOrderClick(order);
            }
        });

        if (inlineActionLabel != null && inlineActionListener != null) {
            holder.inlineAction.setVisibility(View.VISIBLE);
            holder.inlineAction.setText(inlineActionLabel);
            holder.inlineAction.setOnClickListener(v -> inlineActionListener.onInlineAction(order));
        } else {
            holder.inlineAction.setVisibility(View.GONE);
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView trackingCode;
        final TextView statusPill;
        final TextView packageDesc;
        final TextView routeText;
        final TextView metaText;
        final MaterialButton inlineAction;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            trackingCode = itemView.findViewById(R.id.order_tracking_code);
            statusPill = itemView.findViewById(R.id.order_status_pill);
            packageDesc = itemView.findViewById(R.id.order_package_desc);
            routeText = itemView.findViewById(R.id.order_route_text);
            metaText = itemView.findViewById(R.id.order_meta_text);
            inlineAction = itemView.findViewById(R.id.order_inline_action);
        }
    }
}
