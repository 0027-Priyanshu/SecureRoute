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

import retrofit2.Response;

public class AgentDashboardFragment extends Fragment {

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private DeliveryAdapter adapter;
    private TextView kpiAssigned;
    private TextView kpiTransit;
    private TextView kpiDelivered;
    private TextView kpiFailed;

    private final ActivityResultLauncher<Intent> launcher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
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
        kpiTransit = view.findViewById(R.id.kpi_agent_transit);
        kpiDelivered = view.findViewById(R.id.kpi_agent_delivered);
        kpiFailed = view.findViewById(R.id.kpi_agent_failed);
        MaterialButton openQueueBtn = view.findViewById(R.id.btn_view_agent_deliveries);
        RecyclerView recycler = view.findViewById(R.id.dash_recent_recycler);

        String name = host != null && host.getTokenManager().getFullName() != null
                ? host.getTokenManager().getFullName() : "Courier";
        greeting.setText("Courier Hub • " + name);

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new DeliveryAdapter(delivery -> {
            Intent intent = new Intent(requireContext(), DeliveryDetailActivity.class);
            intent.putExtra(DeliveryDetailActivity.EXTRA_DELIVERY_ID, delivery.id);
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

    private void loadData() {
        if (host == null) {
            return;
        }
        swipeRefresh.setRefreshing(true);
        stateHelper.showLoading("Loading route assignments...");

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
                    kpiTransit.setText(String.valueOf(s.pickedUpCount + s.inTransitCount));
                    kpiDelivered.setText(String.valueOf(s.deliveredCount));
                    kpiFailed.setText(String.valueOf(s.failedCount));
                }
            }

            @Override
            public void onFailure(Throwable t) {
            }
        });

        callTracker.enqueue(host.getApiService().listDeliveriesPaged(null, null, 0, 5), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<PageResult<DeliveryDto>> response) {
                if (!isAdded()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    if (response.body().items == null || response.body().items.isEmpty()) {
                        adapter.submitList(Collections.emptyList());
                        stateHelper.showEmpty("No Assigned Deliveries", "New routes assigned by dispatch will appear here.");
                    } else {
                        stateHelper.hide();
                        adapter.submitList(response.body().items);
                    }
                } else {
                    stateHelper.showError(ApiErrorParser.fromResponse(response), AgentDashboardFragment.this::loadData);
                }
            }

            @Override
            public void onFailure(Throwable t) {
                if (!isAdded()) {
                    return;
                }
                swipeRefresh.setRefreshing(false);
                String msg = ApiErrorParser.fromThrowable(t);
                if (adapter.getItemCount() == 0) {
                    stateHelper.showError(msg, AgentDashboardFragment.this::loadData);
                } else {
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        callTracker.dispose();
    }
}
