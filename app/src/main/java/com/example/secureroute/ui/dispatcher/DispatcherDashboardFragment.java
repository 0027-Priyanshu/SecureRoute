package com.example.secureroute.ui.dispatcher;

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
import com.example.secureroute.data.model.DeliveryModels.AssignDeliveryRequest;
import com.example.secureroute.data.model.DeliveryModels.CreateDeliveryRequest;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDashboardSummary;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.data.model.OrderModels.OrderDashboardSummary;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.adapter.DeliveryAdapter;
import com.example.secureroute.ui.adapter.OrderAdapter;
import com.example.secureroute.ui.common.AgentPickerDialog;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.detail.DeliveryDetailActivity;
import com.example.secureroute.ui.detail.OrderDetailActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import retrofit2.Response;

public class DispatcherDashboardFragment extends Fragment {

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private OrderAdapter unassignedAdapter;
    private DeliveryAdapter failedAdapter;
    private DeliveryAdapter recentAdapter;
    private View unassignedSection;
    private View failedSection;
    private TextView unassignedHint;
    private TextView failedHint;
    private TextView recentHeader;
    private TextView recentEmptyNote;

    private TextView kpiUnassigned;
    private TextView kpiPendingAssign;
    private TextView kpiAssigned;
    private TextView kpiPickedUp;
    private TextView kpiInTransit;
    private TextView kpiDelivered;
    private TextView kpiFailed;
    private TextView kpiTotalDeliveries;

    private boolean assignmentInFlight = false;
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
        return inflater.inflate(R.layout.fragment_dispatcher_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        callTracker.reset();

        swipeRefresh = view.findViewById(R.id.dash_swipe);
        stateHelper = new ViewStateHelper(view);
        TextView greeting = view.findViewById(R.id.dash_greeting);

        kpiUnassigned = view.findViewById(R.id.kpi_unassigned);
        kpiPendingAssign = view.findViewById(R.id.kpi_pending_assign);
        kpiAssigned = view.findViewById(R.id.kpi_assigned);
        kpiPickedUp = view.findViewById(R.id.kpi_picked_up);
        kpiInTransit = view.findViewById(R.id.kpi_in_transit);
        kpiDelivered = view.findViewById(R.id.kpi_delivered);
        kpiFailed = view.findViewById(R.id.kpi_failed);
        kpiTotalDeliveries = view.findViewById(R.id.kpi_total_deliveries);

        unassignedSection = view.findViewById(R.id.dash_unassigned_section);
        failedSection = view.findViewById(R.id.dash_failed_section);
        unassignedHint = view.findViewById(R.id.dash_unassigned_hint);
        failedHint = view.findViewById(R.id.dash_failed_hint);
        recentHeader = view.findViewById(R.id.dash_recent_header);
        recentEmptyNote = view.findViewById(R.id.dash_recent_empty_note);

        MaterialButton openQueueBtn = view.findViewById(R.id.btn_open_queue);
        MaterialButton openDeliveriesBtn = view.findViewById(R.id.btn_open_deliveries);
        RecyclerView unassignedRecycler = view.findViewById(R.id.dash_unassigned_recycler);
        RecyclerView failedRecycler = view.findViewById(R.id.dash_failed_recycler);
        RecyclerView recentRecycler = view.findViewById(R.id.dash_recent_recycler);

        String name = host != null && host.getTokenManager().getFullName() != null
                ? host.getTokenManager().getFullName() : "Dispatcher";
        greeting.setText("Dispatch Control • " + name);

        unassignedRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        unassignedAdapter = new OrderAdapter(
                order -> {
                    Intent intent = new Intent(requireContext(), OrderDetailActivity.class);
                    intent.putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id);
                    reloadOnNextResume = true;
                    launcher.launch(intent);
                },
                "Assign Agent",
                this::assignOrderToAgent
        );
        unassignedRecycler.setAdapter(unassignedAdapter);

        failedRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        failedAdapter = new DeliveryAdapter(delivery -> openDeliveryDetail(delivery.id));
        failedRecycler.setAdapter(failedAdapter);

        recentRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recentAdapter = new DeliveryAdapter(delivery -> openDeliveryDetail(delivery.id));
        recentRecycler.setAdapter(recentAdapter);

        openQueueBtn.setOnClickListener(v -> {
            if (host != null) {
                host.navigateToTab(R.id.nav_dispatcher_queue);
            }
        });
        openDeliveriesBtn.setOnClickListener(v -> {
            if (host != null) {
                host.navigateToTab(R.id.nav_dispatcher_deliveries);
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

    private void openDeliveryDetail(String deliveryId) {
        Intent intent = new Intent(requireContext(), DeliveryDetailActivity.class);
        intent.putExtra(DeliveryDetailActivity.EXTRA_DELIVERY_ID, deliveryId);
        reloadOnNextResume = true;
        launcher.launch(intent);
    }

    private void assignOrderToAgent(OrderDto order) {
        if (host == null || assignmentInFlight) {
            return;
        }
        assignmentInFlight = true;
        AgentPickerDialog.show(
                requireContext(),
                host.getApiService(),
                callTracker,
                "Assign " + order.trackingCode,
                () -> {
                    assignmentInFlight = false;
                    host.handleUnauthorized();
                },
                agent -> {
                    swipeRefresh.setRefreshing(true);
                    callTracker.enqueue(
                            host.getApiService().createDelivery(new CreateDeliveryRequest(order.id)),
                            new CallTracker.ResultHandler<>() {
                                @Override
                                public void onResult(Response<DeliveryDto> createResp) {
                                    if (!isAdded()) {
                                        assignmentInFlight = false;
                                        return;
                                    }
                                    if (createResp.code() == 401) {
                                        assignmentInFlight = false;
                                        host.handleUnauthorized();
                                        return;
                                    }
                                    if (!createResp.isSuccessful() || createResp.body() == null) {
                                        assignmentInFlight = false;
                                        swipeRefresh.setRefreshing(false);
                                        Toast.makeText(requireContext(), ApiErrorParser.fromResponse(createResp), Toast.LENGTH_SHORT).show();
                                        return;
                                    }
                                    String deliveryId = createResp.body().id;
                                    callTracker.enqueue(
                                            host.getApiService().assignDelivery(deliveryId, new AssignDeliveryRequest(agent.id)),
                                            new CallTracker.ResultHandler<>() {
                                                @Override
                                                public void onResult(Response<DeliveryDto> assignResp) {
                                                    assignmentInFlight = false;
                                                    if (!isAdded()) {
                                                        return;
                                                    }
                                                    if (assignResp.code() == 401) {
                                                        host.handleUnauthorized();
                                                        return;
                                                    }
                                                    if (assignResp.isSuccessful()) {
                                                        Toast.makeText(requireContext(), "Assigned to " + agent.fullName, Toast.LENGTH_SHORT).show();
                                                    } else {
                                                        Toast.makeText(requireContext(), ApiErrorParser.fromResponse(assignResp), Toast.LENGTH_SHORT).show();
                                                    }
                                                    loadData();
                                                }

                                                @Override
                                                public void onFailure(Throwable t) {
                                                    assignmentInFlight = false;
                                                    if (!isAdded()) {
                                                        return;
                                                    }
                                                    swipeRefresh.setRefreshing(false);
                                                    Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                                                }
                                            }
                                    );
                                }

                                @Override
                                public void onFailure(Throwable t) {
                                    assignmentInFlight = false;
                                    if (!isAdded()) {
                                        return;
                                    }
                                    swipeRefresh.setRefreshing(false);
                                    Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                                }
                            }
                    );
                },
                () -> assignmentInFlight = false
        );
    }

    private void loadData() {
        if (host == null) {
            return;
        }
        swipeRefresh.setRefreshing(true);
        if (!hasLoadedOnce) {
            stateHelper.showLoading("Loading dispatch operations...");
        }
        firstErrorMessage = null;
        AtomicInteger remaining = new AtomicInteger(5);
        AtomicInteger failures = new AtomicInteger(0);

        callTracker.enqueue(host.getApiService().getOrderSummary(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<OrderDashboardSummary> response) {
                if (!isAdded()) {
                    return;
                }
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    kpiUnassigned.setText(String.valueOf(response.body().unassignedCount));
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
                    kpiPendingAssign.setText(String.valueOf(s.pendingAssignmentCount));
                    kpiAssigned.setText(String.valueOf(s.assignedCount));
                    kpiPickedUp.setText(String.valueOf(s.pickedUpCount));
                    kpiInTransit.setText(String.valueOf(s.inTransitCount));
                    kpiDelivered.setText(String.valueOf(s.deliveredCount));
                    kpiFailed.setText(String.valueOf(s.failedCount));
                    kpiTotalDeliveries.setText(String.valueOf(s.totalDeliveries));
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

        callTracker.enqueue(host.getApiService().listOrdersPaged(null, null, true, 0, 5), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<PageResult<OrderDto>> response) {
                if (!isAdded()) {
                    return;
                }
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    PageResult<OrderDto> page = response.body();
                    if (page.items != null && !page.items.isEmpty()) {
                        unassignedSection.setVisibility(View.VISIBLE);
                        unassignedHint.setText(page.totalElements + " waiting");
                        unassignedAdapter.submitList(page.items);
                    } else {
                        unassignedSection.setVisibility(View.GONE);
                        unassignedAdapter.submitList(Collections.emptyList());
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

        callTracker.enqueue(host.getApiService().listDeliveriesPaged("FAILED", null, 0, 5), new CallTracker.ResultHandler<>() {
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
                    PageResult<DeliveryDto> page = response.body();
                    if (page.items != null && !page.items.isEmpty()) {
                        failedSection.setVisibility(View.VISIBLE);
                        failedHint.setText(page.totalElements + " failed");
                        failedAdapter.submitList(page.items);
                    } else {
                        failedSection.setVisibility(View.GONE);
                        failedAdapter.submitList(Collections.emptyList());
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
                        recentAdapter.submitList(Collections.emptyList());
                        recentEmptyNote.setVisibility(View.VISIBLE);
                    } else {
                        recentEmptyNote.setVisibility(View.GONE);
                        recentAdapter.submitList(response.body().items);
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
        boolean allFailed = failures.get() >= 5;
        boolean hasAnyItems = unassignedAdapter.getItemCount() > 0
                || failedAdapter.getItemCount() > 0
                || recentAdapter.getItemCount() > 0;

        if (allFailed && !hasLoadedOnce) {
            recentHeader.setVisibility(View.GONE);
            recentEmptyNote.setVisibility(View.GONE);
            stateHelper.showError(firstErrorMessage != null ? firstErrorMessage : "Failed to load dispatch data", this::loadData);
            return;
        }

        hasLoadedOnce = true;
        recentHeader.setVisibility(View.VISIBLE);
        if (!hasAnyItems && failures.get() == 0) {
            recentHeader.setVisibility(View.GONE);
            recentEmptyNote.setVisibility(View.GONE);
            stateHelper.showEmpty("No Dispatch Activity Yet", "Incoming customer orders awaiting assignment will appear here.");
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
