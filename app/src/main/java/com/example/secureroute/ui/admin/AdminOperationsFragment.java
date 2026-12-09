package com.example.secureroute.ui.admin;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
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
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.adapter.DeliveryAdapter;
import com.example.secureroute.ui.adapter.OrderAdapter;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.detail.DeliveryDetailActivity;
import com.example.secureroute.ui.detail.OrderDetailActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Response;

public class AdminOperationsFragment extends Fragment {

    private static final int PAGE_SIZE = 15;

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private RecyclerView recycler;
    private OrderAdapter orderAdapter;
    private DeliveryAdapter deliveryAdapter;
    private TextView countLabel;
    private MaterialButton loadMoreButton;

    private boolean showingDeliveries = false;
    private String currentSearch = "";
    private int currentPage = 0;
    private final List<OrderDto> ordersAccum = new ArrayList<>();
    private final List<DeliveryDto> deliveriesAccum = new ArrayList<>();

    private final ActivityResultLauncher<Intent> launcher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    loadCurrent(true);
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
        TabLayout tabs = view.findViewById(R.id.list_mode_tabs);
        View chipsScroll = view.findViewById(R.id.list_chips_scroll);
        TextInputLayout searchLayout = view.findViewById(R.id.list_search_layout);
        TextInputEditText searchInput = view.findViewById(R.id.list_search_input);
        recycler = view.findViewById(R.id.list_recycler);

        chipsScroll.setVisibility(View.GONE);
        tabs.setVisibility(View.VISIBLE);
        tabs.addTab(tabs.newTab().setText("All Orders"));
        tabs.addTab(tabs.newTab().setText("All Deliveries"));
        searchLayout.setHint("Search tracking code, recipient, or address");

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        orderAdapter = new OrderAdapter(order -> {
            Intent intent = new Intent(requireContext(), OrderDetailActivity.class);
            intent.putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id);
            launcher.launch(intent);
        });
        deliveryAdapter = new DeliveryAdapter(delivery -> {
            Intent intent = new Intent(requireContext(), DeliveryDetailActivity.class);
            intent.putExtra(DeliveryDetailActivity.EXTRA_DELIVERY_ID, delivery.id);
            launcher.launch(intent);
        });
        recycler.setAdapter(orderAdapter);

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showingDeliveries = tab.getPosition() == 1;
                recycler.setAdapter(showingDeliveries ? deliveryAdapter : orderAdapter);
                loadCurrent(true);
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                currentSearch = v.getText() != null ? v.getText().toString().trim() : "";
                loadCurrent(true);
                return true;
            }
            return false;
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String next = s != null ? s.toString().trim() : "";
                if (!next.equals(currentSearch)) {
                    currentSearch = next;
                    loadCurrent(true);
                }
            }
        });

        swipeRefresh.setOnRefreshListener(() -> loadCurrent(true));
        loadMoreButton.setOnClickListener(v -> loadCurrent(false));
        loadCurrent(true);
    }

    private void loadCurrent(boolean reset) {
        if (host == null) {
            return;
        }
        if (reset) {
            currentPage = 0;
        } else {
            currentPage++;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.cancelAll();
        String q = currentSearch.isEmpty() ? null : currentSearch;

        if (!showingDeliveries) {
            if (reset && ordersAccum.isEmpty()) {
                stateHelper.showLoading("Loading orders...");
            }
            callTracker.enqueue(host.getApiService().listOrdersPaged(null, q, false, currentPage, PAGE_SIZE), new CallTracker.ResultHandler<>() {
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
                            ordersAccum.clear();
                        }
                        if (page.items != null) {
                            ordersAccum.addAll(page.items);
                        }
                        orderAdapter.submitList(new ArrayList<>(ordersAccum));
                        countLabel.setText("Showing " + ordersAccum.size() + " of " + page.totalElements + " orders");
                        loadMoreButton.setVisibility(page.page + 1 < page.totalPages ? View.VISIBLE : View.GONE);
                        if (ordersAccum.isEmpty()) {
                            stateHelper.showEmpty("No Orders Found", "No orders match the current query.");
                        } else {
                            stateHelper.hide();
                        }
                    } else if (ordersAccum.isEmpty()) {
                        stateHelper.showError(ApiErrorParser.fromResponse(response), () -> loadCurrent(true));
                    }
                }

                @Override
                public void onFailure(Throwable t) {
                    if (!isAdded()) {
                        return;
                    }
                    swipeRefresh.setRefreshing(false);
                    if (ordersAccum.isEmpty()) {
                        stateHelper.showError(ApiErrorParser.fromThrowable(t), () -> loadCurrent(true));
                    } else {
                        Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                    }
                }
            });
        } else {
            if (reset && deliveriesAccum.isEmpty()) {
                stateHelper.showLoading("Loading deliveries...");
            }
            callTracker.enqueue(host.getApiService().listDeliveriesPaged(null, q, currentPage, PAGE_SIZE), new CallTracker.ResultHandler<>() {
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
                        PageResult<DeliveryDto> page = response.body();
                        if (reset) {
                            deliveriesAccum.clear();
                        }
                        if (page.items != null) {
                            deliveriesAccum.addAll(page.items);
                        }
                        deliveryAdapter.submitList(new ArrayList<>(deliveriesAccum));
                        countLabel.setText("Showing " + deliveriesAccum.size() + " of " + page.totalElements + " deliveries");
                        loadMoreButton.setVisibility(page.page + 1 < page.totalPages ? View.VISIBLE : View.GONE);
                        if (deliveriesAccum.isEmpty()) {
                            stateHelper.showEmpty("No Deliveries Found", "No deliveries match the current query.");
                        } else {
                            stateHelper.hide();
                        }
                    } else if (deliveriesAccum.isEmpty()) {
                        stateHelper.showError(ApiErrorParser.fromResponse(response), () -> loadCurrent(true));
                    }
                }

                @Override
                public void onFailure(Throwable t) {
                    if (!isAdded()) {
                        return;
                    }
                    swipeRefresh.setRefreshing(false);
                    if (deliveriesAccum.isEmpty()) {
                        stateHelper.showError(ApiErrorParser.fromThrowable(t), () -> loadCurrent(true));
                    } else {
                        Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        callTracker.dispose();
    }
}
