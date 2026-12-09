package com.example.secureroute.ui.admin;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.secureroute.R;
import com.example.secureroute.data.model.AdminModels.AdminDashboardSummary;
import com.example.secureroute.data.model.AuditModels.AuditVerificationResponse;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;

import retrofit2.Response;

public class AdminDashboardFragment extends Fragment {

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private TextView kpiUsers;
    private TextView kpiUsersSub;
    private TextView kpiAudit;
    private TextView kpiOrders;
    private TextView kpiDeliveries;
    private TextView rolesBreakdown;
    private TextView verifyResultText;
    private MaterialButton verifyButton;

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
        return inflater.inflate(R.layout.fragment_admin_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        callTracker.reset();

        swipeRefresh = view.findViewById(R.id.dash_swipe);
        stateHelper = new ViewStateHelper(view);
        TextView greeting = view.findViewById(R.id.dash_greeting);
        kpiUsers = view.findViewById(R.id.kpi_admin_users);
        kpiUsersSub = view.findViewById(R.id.kpi_admin_users_sub);
        kpiAudit = view.findViewById(R.id.kpi_admin_audit);
        kpiOrders = view.findViewById(R.id.kpi_admin_orders);
        kpiDeliveries = view.findViewById(R.id.kpi_admin_deliveries);
        rolesBreakdown = view.findViewById(R.id.kpi_admin_roles_breakdown);
        verifyResultText = view.findViewById(R.id.audit_verify_result_text);
        verifyButton = view.findViewById(R.id.btn_verify_chain);
        MaterialButton usersBtn = view.findViewById(R.id.btn_admin_users);
        MaterialButton auditBtn = view.findViewById(R.id.btn_admin_audit);

        String name = host != null && host.getTokenManager().getFullName() != null
                ? host.getTokenManager().getFullName() : "Administrator";
        greeting.setText("System Control • " + name);

        verifyButton.setOnClickListener(v -> verifyChain());
        usersBtn.setOnClickListener(v -> {
            if (host != null) {
                host.navigateToTab(R.id.nav_admin_users);
            }
        });
        auditBtn.setOnClickListener(v -> {
            if (host != null) {
                host.navigateToTab(R.id.nav_admin_audit);
            }
        });
        swipeRefresh.setOnRefreshListener(this::loadSummary);
        loadSummary();
    }

    private void loadSummary() {
        if (host == null) {
            return;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.enqueue(host.getApiService().getAdminSummary(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<AdminDashboardSummary> response) {
                if (!isAdded()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    stateHelper.hide();
                    AdminDashboardSummary s = response.body();
                    kpiUsers.setText(String.valueOf(s.totalUsers));
                    kpiUsersSub.setText("Total Users (" + s.activeUsers + " active)");
                    kpiAudit.setText(String.valueOf(s.totalAuditEvents));
                    kpiOrders.setText(String.valueOf(s.totalOrders));
                    kpiDeliveries.setText(String.valueOf(s.totalDeliveries));
                    rolesBreakdown.setText(
                            "Customers: " + s.customerCount
                                    + "  •  Dispatchers: " + s.dispatcherCount
                                    + "\nDelivery Agents: " + s.agentCount
                                    + "  •  Admins: " + s.adminCount
                    );
                } else {
                    stateHelper.showError(ApiErrorParser.fromResponse(response), AdminDashboardFragment.this::loadSummary);
                }
            }

            @Override
            public void onFailure(Throwable t) {
                if (!isAdded()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                stateHelper.showError(ApiErrorParser.fromThrowable(t), AdminDashboardFragment.this::loadSummary);
            }
        });
    }

    private void verifyChain() {
        if (host == null) {
            return;
        }
        verifyButton.setEnabled(false);
        verifyResultText.setText("Verifying SHA-256 hash chain...");
        callTracker.enqueue(host.getApiService().verifyAuditChain(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<AuditVerificationResponse> response) {
                if (!isAdded()) {
                    return;
                }
                verifyButton.setEnabled(true);
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    AuditVerificationResponse v = response.body();
                    if (v.valid) {
                        verifyResultText.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_success));
                        verifyResultText.setText("VERIFIED • " + v.totalEvents + " events checked: " + v.message);
                    } else {
                        verifyResultText.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_danger));
                        verifyResultText.setText("TAMPER ALERT at seq #" + v.brokenAtSequence + ": " + v.message);
                    }
                } else {
                    verifyResultText.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_danger));
                    verifyResultText.setText(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Throwable t) {
                if (!isAdded()) {
                    return;
                }
                verifyButton.setEnabled(true);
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
