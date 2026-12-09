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
import com.example.secureroute.data.model.AuditModels.AuditEventDto;
import com.example.secureroute.util.DateTimeHelper;

import java.util.Objects;

public class AuditAdapter extends ListAdapter<AuditEventDto, AuditAdapter.ViewHolder> {

    public interface OnAuditClickListener {
        void onAuditClick(AuditEventDto event);
    }

    private final OnAuditClickListener clickListener;

    public AuditAdapter(OnAuditClickListener clickListener) {
        super(DIFF_CALLBACK);
        this.clickListener = clickListener;
    }

    private static final DiffUtil.ItemCallback<AuditEventDto> DIFF_CALLBACK = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull AuditEventDto oldItem, @NonNull AuditEventDto newItem) {
            return oldItem.sequenceNumber == newItem.sequenceNumber;
        }

        @Override
        public boolean areContentsTheSame(@NonNull AuditEventDto oldItem, @NonNull AuditEventDto newItem) {
            return Objects.equals(oldItem.eventHash, newItem.eventHash);
        }
    };

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_audit_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AuditEventDto event = getItem(position);
        holder.action.setText(event.action);
        holder.seqPill.setText("#" + event.sequenceNumber);
        String shortId = event.entityId != null && event.entityId.length() > 14
                ? event.entityId.substring(0, 14) + "…"
                : event.entityId;
        holder.entity.setText(event.entityType + " • " + shortId);
        holder.meta.setText(
                "Actor: " + event.actorRole + " • " + DateTimeHelper.formatFull(event.eventTimestamp)
        );
        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) {
                clickListener.onAuditClick(event);
            }
        });
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView action;
        final TextView seqPill;
        final TextView entity;
        final TextView meta;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            action = itemView.findViewById(R.id.audit_action);
            seqPill = itemView.findViewById(R.id.audit_seq_pill);
            entity = itemView.findViewById(R.id.audit_entity);
            meta = itemView.findViewById(R.id.audit_meta);
        }
    }
}
