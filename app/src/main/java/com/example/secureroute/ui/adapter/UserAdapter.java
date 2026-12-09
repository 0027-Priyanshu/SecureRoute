package com.example.secureroute.ui.adapter;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.secureroute.R;
import com.example.secureroute.data.model.AuthModels.UserDto;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.StatusStyleHelper;

import java.util.Objects;

public class UserAdapter extends ListAdapter<UserDto, UserAdapter.ViewHolder> {

    public interface OnUserClickListener {
        void onUserClick(UserDto user);
    }

    private final OnUserClickListener clickListener;

    public UserAdapter(OnUserClickListener clickListener) {
        super(DIFF_CALLBACK);
        this.clickListener = clickListener;
    }

    private static final DiffUtil.ItemCallback<UserDto> DIFF_CALLBACK = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull UserDto oldItem, @NonNull UserDto newItem) {
            return Objects.equals(oldItem.id, newItem.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull UserDto oldItem, @NonNull UserDto newItem) {
            return Objects.equals(oldItem.role, newItem.role)
                    && oldItem.active == newItem.active
                    && Objects.equals(oldItem.fullName, newItem.fullName)
                    && Objects.equals(oldItem.email, newItem.email);
        }
    };

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_user_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        UserDto user = getItem(position);
        holder.fullName.setText(user.fullName);
        holder.email.setText(user.email);
        StatusStyleHelper.applyPill(holder.rolePill, user.role);

        int activeText = user.active ? R.color.sr_success : R.color.sr_danger;
        int activeBg = user.active ? R.color.sr_success_bg : R.color.sr_danger_bg;
        holder.activePill.setText(user.active ? "Active" : "Disabled");
        holder.activePill.setTextColor(ContextCompat.getColor(holder.activePill.getContext(), activeText));
        holder.activePill.setBackgroundResource(R.drawable.bg_status_pill);
        ViewCompat.setBackgroundTintList(
                holder.activePill,
                ColorStateList.valueOf(ContextCompat.getColor(holder.activePill.getContext(), activeBg))
        );

        holder.createdAt.setText("Joined " + DateTimeHelper.formatShort(user.createdAt));

        holder.itemView.setOnClickListener(v -> {
            if (clickListener != null) {
                clickListener.onUserClick(user);
            }
        });
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView fullName;
        final TextView rolePill;
        final TextView email;
        final TextView activePill;
        final TextView createdAt;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            fullName = itemView.findViewById(R.id.user_full_name);
            rolePill = itemView.findViewById(R.id.user_role_pill);
            email = itemView.findViewById(R.id.user_email);
            activePill = itemView.findViewById(R.id.user_active_pill);
            createdAt = itemView.findViewById(R.id.user_created_at);
        }
    }
}
