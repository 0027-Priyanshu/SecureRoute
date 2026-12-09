package com.example.secureroute.ui.agent;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.secureroute.R;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDashboardSummary;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.adapter.DeliveryAdapter;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.detail.DeliveryDetailActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import retrofit2.Response;

public class AgentDashboardFragment extends Fragment {

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private DeliveryAdapter adapter;
    private TextView kpiAssigned;
    private TextView kpiPickedUp;
    private TextView kpiTransit;
    private TextView kpiDelivered;
    private TextView kpiFailed;
    private TextView kpiTotal;

    private boolean hasLoadedOnce = false;
    private boolean reloadOnNextResume = false;
    private String firstErrorMessage = null;

    private final ActivityResultLauncher<Intent> launcher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    reloadOnNextResume = false;
                    loadData();
                }
            });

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
        return inflater.inflate(R.layout.fragment_agent_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        callTracker.reset();

        swipeRefresh = view.findViewById(R.id.dash_swipe);
        stateHelper = new ViewStateHelper(view);
        TextView greeting = view.findViewById(R.id.dash_greeting);
        kpiAssigned = view.findViewById(R.id.kpi_agent_assigned);
        kpiPickedUp = view.findViewById(R.id.kpi_agent_picked_up);
        kpiTransit = view.findViewById(R.id.kpi_agent_transit);
        kpiDelivered = view.findViewById(R.id.kpi_agent_delivered);
        kpiFailed = view.findViewById(R.id.kpi_agent_failed);
        kpiTotal = view.findViewById(R.id.kpi_agent_total);
        MaterialButton openQueueBtn = view.findViewById(R.id.btn_view_agent_deliveries);
        RecyclerView recycler = view.findViewById(R.id.dash_recent_recycler);

        String name = host != null && host.getTokenManager().getFullName() != null
                ? host.getTokenManager().getFullName() : "Courier";
        greeting.setText("Courier Hub • " + name);

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new DeliveryAdapter(delivery -> {
            Intent intent = new Intent(requireContext(), DeliveryDetailActivity.class);
            intent.putExtra(DeliveryDetailActivity.EXTRA_DELIVERY_ID, delivery.id);
            reloadOnNextResume = true;
            launcher.launch(intent);
        });
        recycler.setAdapter(adapter);

        openQueueBtn.setOnClickListener(v -> {
            if (host != null) {
                host.navigateToTab(R.id.nav_agent_deliveries);
            }
        });
        swipeRefresh.setOnRefreshListener(this::loadData);
        loadData();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (hasLoadedOnce && reloadOnNextResume) {
            reloadOnNextResume = false;
            loadData();
        }
    }

    private void loadData() {
        if (host == null) {
            return;
        }
        swipeRefresh.setRefreshing(true);
        if (!hasLoadedOnce) {
            stateHelper.showLoading("Loading route assignments...");
        }
        firstErrorMessage = null;
        AtomicInteger remaining = new AtomicInteger(2);
        AtomicInteger failures = new AtomicInteger(0);

        callTracker.enqueue(host.getApiService().getDeliverySummary(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<DeliveryDashboardSummary> response) {
                if (!isAdded()) {
                    return;
                }
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    DeliveryDashboardSummary s = response.body();
                    kpiAssigned.setText(String.valueOf(s.assignedCount));
                    kpiPickedUp.setText(String.valueOf(s.pickedUpCount));
                    kpiTransit.setText(String.valueOf(s.inTransitCount));
                    kpiDelivered.setText(String.valueOf(s.deliveredCount));
                    kpiFailed.setText(String.valueOf(s.failedCount));
                    kpiTotal.setText(String.valueOf(s.totalDeliveries));
                } else {
                    recordFailure(failures, ApiErrorParser.fromResponse(response));
                }
                onBatchCallDone(remaining, failures);
            }

            @Override
            public void onFailure(Throwable t) {
                if (!isAdded()) {
                    return;
                }
                recordFailure(failures, ApiErrorParser.fromThrowable(t));
                onBatchCallDone(remaining, failures);
            }
        });

        callTracker.enqueue(host.getApiService().listDeliveriesPaged(null, null, 0, 5), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<PageResult<DeliveryDto>> response) {
                if (!isAdded()) {
                    return;
                }
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    if (response.body().items == null || response.body().items.isEmpty()) {
                        adapter.submitList(Collections.emptyList());
                    } else {
                        adapter.submitList(response.body().items);
                    }
                } else {
                    recordFailure(failures, ApiErrorParser.fromResponse(response));
                }
                onBatchCallDone(remaining, failures);
            }

            @Override
            public void onFailure(Throwable t) {
                if (!isAdded()) {
                    return;
                }
                recordFailure(failures, ApiErrorParser.fromThrowable(t));
                onBatchCallDone(remaining, failures);
            }
        });
    }

    private void recordFailure(AtomicInteger failures, String message) {
        failures.incrementAndGet();
        if (firstErrorMessage == null && message != null && !message.isEmpty()) {
            firstErrorMessage = message;
        }
    }

    private void onBatchCallDone(AtomicInteger remaining, AtomicInteger failures) {
        if (remaining.decrementAndGet() > 0) {
            return;
        }
        swipeRefresh.setRefreshing(false);
        if (failures.get() >= 2 && !hasLoadedOnce) {
            stateHelper.showError(firstErrorMessage != null ? firstErrorMessage : "Failed to load route summary", this::loadData);
            return;
        }
        hasLoadedOnce = true;
        if (adapter.getItemCount() == 0 && failures.get() == 0) {
            stateHelper.showEmpty("No Assigned Deliveries", "New routes assigned by dispatch will appear here.");
        } else {
            stateHelper.hide();
            if (failures.get() > 0 && firstErrorMessage != null) {
                Toast.makeText(requireContext(), firstErrorMessage, Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        callTracker.dispose();
    }
}
