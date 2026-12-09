package com.example.secureroute.ui.common;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.secureroute.BuildConfig;
import com.example.secureroute.R;
import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.model.AuthModels.UserDto;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.button.MaterialButton;

import retrofit2.Response;

public class ProfileFragment extends Fragment {

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private TextView nameView;
    private TextView emailView;
    private TextView rolePill;
    private TextView statusView;
    private TextView createdView;
    private TextView userIdView;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof SessionHost) {
            host = (SessionHost) context;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        callTracker.reset();

        swipeRefresh = view.findViewById(R.id.profile_swipe);
        nameView = view.findViewById(R.id.profile_name);
        emailView = view.findViewById(R.id.profile_email);
        rolePill = view.findViewById(R.id.profile_role_pill);
        statusView = view.findViewById(R.id.profile_status);
        createdView = view.findViewById(R.id.profile_created);
        userIdView = view.findViewById(R.id.profile_user_id);
        TextView endpointView = view.findViewById(R.id.profile_endpoint);
        MaterialButton logoutBtn = view.findViewById(R.id.profile_logout_button);

        endpointView.setText("API Base: " + BuildConfig.API_BASE_URL);
        bindCachedProfile();

        swipeRefresh.setOnRefreshListener(this::loadMe);
        logoutBtn.setOnClickListener(v -> {
            if (host != null) {
                host.requestLogoutConfirmation();
            }
        });
        loadMe();
    }

    private void bindCachedProfile() {
        if (host == null) {
            return;
        }
        TokenManager tm = host.getTokenManager();
        nameView.setText(tm.getFullName() != null ? tm.getFullName() : "User");
        emailView.setText(tm.getEmail() != null ? tm.getEmail() : "");
        StatusStyleHelper.applyPill(rolePill, tm.getRole());
        statusView.setText("Account Status: Active");
        createdView.setText("Synced from encrypted session");
        userIdView.setText("User ID: " + (tm.getUserId() != null ? tm.getUserId() : "—"));
    }

    private void loadMe() {
        if (host == null) {
            return;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.enqueue(host.getApiService().me(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<UserDto> response) {
                if (!isAdded()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    UserDto u = response.body();
                    nameView.setText(u.fullName);
                    emailView.setText(u.email);
                    StatusStyleHelper.applyPill(rolePill, u.role);
                    statusView.setText("Account Status: " + (u.active ? "Active" : "Disabled"));
                    createdView.setText("Member Since: " + DateTimeHelper.formatFull(u.createdAt));
                    userIdView.setText("User ID: " + u.id);
                } else {
                    Toast.makeText(requireContext(), ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Throwable t) {
                if (!isAdded()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        callTracker.dispose();
    }
}
