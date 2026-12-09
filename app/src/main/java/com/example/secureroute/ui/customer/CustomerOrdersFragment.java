package com.example.secureroute.ui.customer;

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
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Response;

public class CustomerOrdersFragment extends Fragment {

    private static final int PAGE_SIZE = 15;
    private static final String[][] FILTERS = {
            {"All", null},
            {"Created", "CREATED"},
            {"Confirmed", "CONFIRMED"},
            {"In Delivery", "IN_DELIVERY"},
            {"Delivered", "DELIVERED"},
            {"Cancelled", "CANCELLED"}
    };

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private OrderAdapter adapter;
    private TextView countLabel;
    private MaterialButton loadMoreButton;
    private String selectedStatus = null;
    private String currentSearch = "";
    private int currentPage = 0;
    private final List<OrderDto> accumulated = new ArrayList<>();

    private final ActivityResultLauncher<Intent> launcher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    loadOrders(true);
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
        ChipGroup chipGroup = view.findViewById(R.id.list_chip_group);
        RecyclerView recycler = view.findViewById(R.id.list_recycler);
        FloatingActionButton fab = view.findViewById(R.id.list_fab);

        searchLayout.setHint("Search tracking code, recipient, or address");
        fab.setVisibility(View.VISIBLE);
        fab.setOnClickListener(v -> launcher.launch(new Intent(requireContext(), CreateOrderActivity.class)));

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new OrderAdapter(order -> {
            Intent intent = new Intent(requireContext(), OrderDetailActivity.class);
            intent.putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id);
            launcher.launch(intent);
        });
        recycler.setAdapter(adapter);

        for (int i = 0; i < FILTERS.length; i++) {
            String label = FILTERS[i][0];
            String statusVal = FILTERS[i][1];
            Chip chip = new Chip(requireContext());
            chip.setId(View.generateViewId());
            chip.setText(label);
            chip.setCheckable(true);
            chip.setChecked(i == 0);
            chip.setTag(statusVal);
            chipGroup.addView(chip);
        }

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                View checked = group.findViewById(checkedIds.get(0));
                selectedStatus = checked != null ? (String) checked.getTag() : null;
                loadOrders(true);
            }
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                currentSearch = v.getText() != null ? v.getText().toString().trim() : "";
                loadOrders(true);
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
                    loadOrders(true);
                }
            }
        });

        swipeRefresh.setOnRefreshListener(() -> loadOrders(true));
        loadMoreButton.setOnClickListener(v -> loadOrders(false));

        loadOrders(true);
    }

    private void loadOrders(boolean reset) {
        if (host == null) {
            return;
        }
        if (reset) {
            currentPage = 0;
            if (accumulated.isEmpty()) {
                stateHelper.showLoading("Loading orders...");
            }
        } else {
            currentPage++;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.cancelAll();
        callTracker.enqueue(
                host.getApiService().listOrdersPaged(
                        selectedStatus,
                        currentSearch.isEmpty() ? null : currentSearch,
                        false,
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
                            countLabel.setText("Showing " + accumulated.size() + " of " + page.totalElements + " orders");
                            loadMoreButton.setVisibility(page.page + 1 < page.totalPages ? View.VISIBLE : View.GONE);
                            if (accumulated.isEmpty()) {
                                stateHelper.showEmpty("No Matching Orders", "Try clearing filters or create a new delivery order.");
                            } else {
                                stateHelper.hide();
                            }
                        } else {
                            if (accumulated.isEmpty()) {
                                stateHelper.showError(ApiErrorParser.fromResponse(response), () -> loadOrders(true));
                            } else {
                                Toast.makeText(requireContext(), ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                            }
                        }
                    }

                    @Override
                    public void onFailure(Throwable t) {
                        if (!isAdded()) {
                            return;
                        }
                        swipeRefresh.setRefreshing(false);
                        if (accumulated.isEmpty()) {
                            stateHelper.showError(ApiErrorParser.fromThrowable(t), () -> loadOrders(true));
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
        callTracker.dispose();
    }
}
