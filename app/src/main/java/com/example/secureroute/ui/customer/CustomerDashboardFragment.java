package com.example.secureroute.ui.customer;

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
import com.example.secureroute.data.model.OrderModels.OrderDashboardSummary;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.adapter.OrderAdapter;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.detail.OrderDetailActivity;
import com.example.secureroute.ui.order.CreateOrderActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;

import java.util.Collections;

import retrofit2.Response;

public class CustomerDashboardFragment extends Fragment {

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private OrderAdapter adapter;
    private TextView kpiTotal;
    private TextView kpiActive;
    private TextView kpiDelivered;
    private TextView kpiCancelled;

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
        return inflater.inflate(R.layout.fragment_customer_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        callTracker.reset();

        swipeRefresh = view.findViewById(R.id.dash_swipe);
        stateHelper = new ViewStateHelper(view);
        TextView greeting = view.findViewById(R.id.dash_greeting);
        kpiTotal = view.findViewById(R.id.kpi_total_orders);
        kpiActive = view.findViewById(R.id.kpi_active_orders);
        kpiDelivered = view.findViewById(R.id.kpi_delivered_orders);
        kpiCancelled = view.findViewById(R.id.kpi_cancelled_orders);
        MaterialButton createBtn = view.findViewById(R.id.btn_create_order);
        MaterialButton viewAllBtn = view.findViewById(R.id.btn_view_all_orders);
        RecyclerView recyclerView = view.findViewById(R.id.dash_recent_recycler);

        String name = host != null && host.getTokenManager().getFullName() != null
                ? host.getTokenManager().getFullName() : "Customer";
        greeting.setText("Welcome, " + name);

        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new OrderAdapter(order -> {
            Intent intent = new Intent(requireContext(), OrderDetailActivity.class);
            intent.putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id);
            launcher.launch(intent);
        });
        recyclerView.setAdapter(adapter);

        createBtn.setOnClickListener(v -> launcher.launch(new Intent(requireContext(), CreateOrderActivity.class)));
        viewAllBtn.setOnClickListener(v -> {
            if (host != null) {
                host.navigateToTab(R.id.nav_customer_orders);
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
        stateHelper.showLoading("Loading shipment summary...");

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
                    OrderDashboardSummary s = response.body();
                    kpiTotal.setText(String.valueOf(s.totalOrders));
                    kpiActive.setText(String.valueOf(s.activeDeliveryCount));
                    kpiDelivered.setText(String.valueOf(s.deliveredCount));
                    kpiCancelled.setText(String.valueOf(s.cancelledCount));
                }
            }

            @Override
            public void onFailure(Throwable t) {
            }
        });

        callTracker.enqueue(host.getApiService().listOrdersPaged(null, null, false, 0, 5), new CallTracker.ResultHandler<>() {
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
                    if (response.body().items == null || response.body().items.isEmpty()) {
                        adapter.submitList(Collections.emptyList());
                        stateHelper.showEmpty("No Orders Yet", "Tap New Order to schedule your first delivery.");
                    } else {
                        stateHelper.hide();
                        adapter.submitList(response.body().items);
                    }
                } else {
                    stateHelper.showError(ApiErrorParser.fromResponse(response), CustomerDashboardFragment.this::loadData);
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
                    stateHelper.showError(msg, CustomerDashboardFragment.this::loadData);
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
