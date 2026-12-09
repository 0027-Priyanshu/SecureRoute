package com.example.secureroute.ui.dispatcher;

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
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.adapter.DeliveryAdapter;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.detail.DeliveryDetailActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Response;

public class DispatcherDeliveriesFragment extends Fragment {

    private static final int PAGE_SIZE = 15;
    private static final String[][] FILTERS = {
            {"All", null},
            {"Pending", "PENDING_ASSIGNMENT"},
            {"Assigned", "ASSIGNED"},
            {"Picked Up", "PICKED_UP"},
            {"In Transit", "IN_TRANSIT"},
            {"Delivered", "DELIVERED"},
            {"Failed", "FAILED"},
            {"Cancelled", "CANCELLED"}
    };

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private DeliveryAdapter adapter;
    private TextView countLabel;
    private MaterialButton loadMoreButton;
    private String selectedStatus = null;
    private String currentSearch = "";
    private int currentPage = 0;
    private final List<DeliveryDto> accumulated = new ArrayList<>();

    private final ActivityResultLauncher<Intent> launcher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    loadDeliveries(true);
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

        searchLayout.setHint("Search tracking, recipient, address, or agent");

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new DeliveryAdapter(delivery -> {
            Intent intent = new Intent(requireContext(), DeliveryDetailActivity.class);
            intent.putExtra(DeliveryDetailActivity.EXTRA_DELIVERY_ID, delivery.id);
            launcher.launch(intent);
        });
        recycler.setAdapter(adapter);

        for (int i = 0; i < FILTERS.length; i++) {
            Chip chip = new Chip(requireContext());
            chip.setId(View.generateViewId());
            chip.setText(FILTERS[i][0]);
            chip.setCheckable(true);
            chip.setChecked(i == 0);
            chip.setTag(FILTERS[i][1]);
            chipGroup.addView(chip);
        }

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                View checked = group.findViewById(checkedIds.get(0));
                selectedStatus = checked != null ? (String) checked.getTag() : null;
                loadDeliveries(true);
            }
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                currentSearch = v.getText() != null ? v.getText().toString().trim() : "";
                loadDeliveries(true);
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
                    loadDeliveries(true);
                }
            }
        });

        swipeRefresh.setOnRefreshListener(() -> loadDeliveries(true));
        loadMoreButton.setOnClickListener(v -> loadDeliveries(false));
        loadDeliveries(true);
    }

    private void loadDeliveries(boolean reset) {
        if (host == null) {
            return;
        }
        if (reset) {
            currentPage = 0;
            if (accumulated.isEmpty()) {
                stateHelper.showLoading("Loading deliveries...");
            }
        } else {
            currentPage++;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.cancelAll();
        callTracker.enqueue(
                host.getApiService().listDeliveriesPaged(
                        selectedStatus,
                        currentSearch.isEmpty() ? null : currentSearch,
                        currentPage,
                        PAGE_SIZE
                ),
                new CallTracker.ResultHandler<>() {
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
                                accumulated.clear();
                            }
                            if (page.items != null) {
                                accumulated.addAll(page.items);
                            }
                            adapter.submitList(new ArrayList<>(accumulated));
                            countLabel.setText("Showing " + accumulated.size() + " of " + page.totalElements + " deliveries");
                            loadMoreButton.setVisibility(page.page + 1 < page.totalPages ? View.VISIBLE : View.GONE);
                            if (accumulated.isEmpty()) {
                                stateHelper.showEmpty("No Deliveries Found", "Try clearing filters or assigning incoming orders.");
                            } else {
                                stateHelper.hide();
                            }
                        } else if (accumulated.isEmpty()) {
                            stateHelper.showError(ApiErrorParser.fromResponse(response), () -> loadDeliveries(true));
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
                            stateHelper.showError(ApiErrorParser.fromThrowable(t), () -> loadDeliveries(true));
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
