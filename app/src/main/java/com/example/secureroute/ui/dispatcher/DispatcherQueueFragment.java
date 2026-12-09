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
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.adapter.OrderAdapter;
import com.example.secureroute.ui.common.AgentPickerDialog;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.detail.OrderDetailActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.SearchDebounceHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Response;

public class DispatcherQueueFragment extends Fragment {

    private static final int PAGE_SIZE = 15;

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();
    private SearchDebounceHelper searchDebounceHelper;

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private OrderAdapter adapter;
    private TextView countLabel;
    private MaterialButton loadMoreButton;
    private String currentSearch = "";
    private int currentPage = 0;
    private final List<OrderDto> accumulated = new ArrayList<>();
    private boolean assignmentInFlight = false;

    private final ActivityResultLauncher<Intent> launcher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    loadQueue(true);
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
        return inflater.inflate(R.layout.fragment_list_screen, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        callTracker.reset();

        swipeRefresh = view.findViewById(R.id.list_swipe_refresh);
        stateHelper = new ViewStateHelper(view);
        countLabel = view.findViewById(R.id.list_count_label);
        loadMoreButton = view.findViewById(R.id.list_load_more_button);
        TextInputLayout searchLayout = view.findViewById(R.id.list_search_layout);
        TextInputEditText searchInput = view.findViewById(R.id.list_search_input);
        View chipsScroll = view.findViewById(R.id.list_chips_scroll);
        RecyclerView recycler = view.findViewById(R.id.list_recycler);

        chipsScroll.setVisibility(View.GONE);
        searchLayout.setHint("Search incoming unassigned orders");

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new OrderAdapter(
                order -> {
                    Intent intent = new Intent(requireContext(), OrderDetailActivity.class);
                    intent.putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id);
                    launcher.launch(intent);
                },
                "Assign Agent",
                this::assignOrderToAgent
        );
        recycler.setAdapter(adapter);

        searchDebounceHelper = SearchDebounceHelper.attach(searchInput, query -> {
            currentSearch = query;
            loadQueue(true);
        });

        swipeRefresh.setOnRefreshListener(() -> loadQueue(true));
        loadMoreButton.setOnClickListener(v -> loadQueue(false));
        loadQueue(true);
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
                                                    swipeRefresh.setRefreshing(false);
                                                    if (assignResp.code() == 401) {
                                                        host.handleUnauthorized();
                                                        return;
                                                    }
                                                    if (assignResp.isSuccessful()) {
                                                        Toast.makeText(requireContext(), "Assigned to " + agent.fullName, Toast.LENGTH_SHORT).show();
                                                        loadQueue(true);
                                                    } else {
                                                        Toast.makeText(requireContext(), ApiErrorParser.fromResponse(assignResp), Toast.LENGTH_SHORT).show();
                                                        loadQueue(true);
                                                    }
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

    private void loadQueue(boolean reset) {
        if (host == null) {
            return;
        }
        if (reset) {
            currentPage = 0;
            if (accumulated.isEmpty()) {
                stateHelper.showLoading("Loading incoming order queue...");
            }
        } else {
            currentPage++;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.cancelAll();
        callTracker.enqueue(
                host.getApiService().listOrdersPaged(
                        null,
                        currentSearch.isEmpty() ? null : currentSearch,
                        true,
                        currentPage,
                        PAGE_SIZE
                ),
                new CallTracker.ResultHandler<>() {
                    @Override
                    public void onResult(Response<PageResult<OrderDto>> response) {
                        if (!isAdded()) {
                            return;
                        }
                        swipeRefresh.setRefreshing(false);
                        if (response.code() == 401) {
                            host.handleUnauthorized();
                            return;
                        }
                        if (response.isSuccessful() && response.body() != null) {
                            PageResult<OrderDto> page = response.body();
                            if (reset) {
                                accumulated.clear();
                            }
                            if (page.items != null) {
                                accumulated.addAll(page.items);
                            }
                            adapter.submitList(new ArrayList<>(accumulated));
                            countLabel.setText("Unassigned queue: " + accumulated.size() + " of " + page.totalElements);
                            loadMoreButton.setVisibility(page.page + 1 < page.totalPages ? View.VISIBLE : View.GONE);
                            if (accumulated.isEmpty()) {
                                stateHelper.showEmpty("Queue Clear", "All created orders already have active deliveries.");
                            } else {
                                stateHelper.hide();
                            }
                        } else if (accumulated.isEmpty()) {
                            stateHelper.showError(ApiErrorParser.fromResponse(response), () -> loadQueue(true));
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
                        if (accumulated.isEmpty()) {
                            stateHelper.showError(ApiErrorParser.fromThrowable(t), () -> loadQueue(true));
                        } else {
                            Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                        }
                    }
                }
        );
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (searchDebounceHelper != null) {
            searchDebounceHelper.cancel();
            searchDebounceHelper = null;
        }
        callTracker.dispose();
    }
}
