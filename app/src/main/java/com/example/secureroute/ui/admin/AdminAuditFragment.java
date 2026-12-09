package com.example.secureroute.ui.admin;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.secureroute.R;
import com.example.secureroute.data.model.AuditModels.AuditEventDto;
import com.example.secureroute.data.model.AuditModels.AuditPageResponse;
import com.example.secureroute.data.model.AuditModels.AuditVerificationResponse;
import com.example.secureroute.ui.adapter.AuditAdapter;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.DateTimeHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Response;

public class AdminAuditFragment extends Fragment {

    private static final int PAGE_SIZE = 20;
    private static final String[][] ENTITY_FILTERS = {
            {"All", null},
            {"Order", "ORDER"},
            {"Delivery", "DELIVERY"},
            {"User", "USER"},
            {"Auth", "AUTH"}
    };

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();
    private final Gson prettyGson = new GsonBuilder().setPrettyPrinting().create();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private AuditAdapter adapter;
    private TextView countLabel;
    private MaterialButton loadMoreButton;
    private TextView bannerSubtitle;
    private MaterialButton bannerButton;

    private String selectedEntityType = null;
    private String actionFilter = "";
    private int currentPage = 0;
    private final List<AuditEventDto> accumulated = new ArrayList<>();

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
        View bannerCard = view.findViewById(R.id.list_banner_card);
        TextView bannerTitle = view.findViewById(R.id.list_banner_title);
        bannerSubtitle = view.findViewById(R.id.list_banner_subtitle);
        bannerButton = view.findViewById(R.id.list_banner_button);
        TextInputLayout searchLayout = view.findViewById(R.id.list_search_layout);
        TextInputEditText searchInput = view.findViewById(R.id.list_search_input);
        ChipGroup chipGroup = view.findViewById(R.id.list_chip_group);
        RecyclerView recycler = view.findViewById(R.id.list_recycler);

        bannerCard.setVisibility(View.VISIBLE);
        bannerTitle.setText("Append-Only Audit Ledger");
        bannerSubtitle.setText("SHA-256 hash-chained & trigger-protected");
        bannerButton.setText("Verify");
        bannerButton.setOnClickListener(v -> verifyChain());

        searchLayout.setHint("Filter by exact action (e.g. ORDER_CREATED)");

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new AuditAdapter(this::showAuditDetailDialog);
        recycler.setAdapter(adapter);

        for (int i = 0; i < ENTITY_FILTERS.length; i++) {
            Chip chip = new Chip(requireContext());
            chip.setId(View.generateViewId());
            chip.setText(ENTITY_FILTERS[i][0]);
            chip.setCheckable(true);
            chip.setChecked(i == 0);
            chip.setTag(ENTITY_FILTERS[i][1]);
            chipGroup.addView(chip);
        }

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                View checked = group.findViewById(checkedIds.get(0));
                selectedEntityType = checked != null ? (String) checked.getTag() : null;
                loadEvents(true);
            }
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                actionFilter = v.getText() != null ? v.getText().toString().trim() : "";
                loadEvents(true);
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
                if (!next.equals(actionFilter)) {
                    actionFilter = next;
                    loadEvents(true);
                }
            }
        });

        swipeRefresh.setOnRefreshListener(() -> loadEvents(true));
        loadMoreButton.setOnClickListener(v -> loadEvents(false));
        loadEvents(true);
    }

    private void verifyChain() {
        if (host == null) {
            return;
        }
        bannerButton.setEnabled(false);
        bannerSubtitle.setText("Verifying cryptographic hash linkage...");
        callTracker.enqueue(host.getApiService().verifyAuditChain(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<AuditVerificationResponse> response) {
                if (!isAdded()) {
                    return;
                }
                bannerButton.setEnabled(true);
                if (response.code() == 401) {
                    host.handleUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    AuditVerificationResponse v = response.body();
                    if (v.valid) {
                        bannerSubtitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_success));
                        bannerSubtitle.setText("VERIFIED (" + v.totalEvents + " events): " + v.message);
                    } else {
                        bannerSubtitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_danger));
                        bannerSubtitle.setText("BROKEN at #" + v.brokenAtSequence + ": " + v.message);
                    }
                } else {
                    bannerSubtitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_danger));
                    bannerSubtitle.setText(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Throwable t) {
                if (!isAdded()) {
                    return;
                }
                bannerButton.setEnabled(true);
                Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showAuditDetailDialog(AuditEventDto ev) {
        String prevStr = ev.previousValue == null || ev.previousValue.isJsonNull()
                ? "null" : prettyGson.toJson(ev.previousValue);
        String newStr = ev.newValue == null || ev.newValue.isJsonNull()
                ? "null" : prettyGson.toJson(ev.newValue);

        String body = "Sequence: #" + ev.sequenceNumber
                + "\nEvent ID: " + ev.eventId
                + "\nTimestamp: " + DateTimeHelper.formatFull(ev.eventTimestamp)
                + "\nActor: " + ev.actorRole + " (" + ev.actorId + ")"
                + "\nEntity: " + ev.entityType + " / " + ev.entityId
                + "\nAction: " + ev.action
                + "\nCorrelation ID: " + (ev.correlationId != null ? ev.correlationId : "—")
                + "\n\nPrevious Value:\n" + prevStr
                + "\n\nNew Value:\n" + newStr
                + "\n\nPrev Hash:\n" + ev.prevHash
                + "\n\nEvent Hash:\n" + ev.eventHash;

        ScrollView scroll = new ScrollView(requireContext());
        TextView tv = new TextView(requireContext());
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad / 2, pad, pad / 2);
        tv.setText(body);
        tv.setTextSize(12f);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        scroll.addView(tv);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Immutable Audit Event #" + ev.sequenceNumber)
                .setView(scroll)
                .setPositiveButton("Close", null)
                .show();
    }

    private void loadEvents(boolean reset) {
        if (host == null) {
            return;
        }
        if (reset) {
            currentPage = 0;
            if (accumulated.isEmpty()) {
                stateHelper.showLoading("Loading audit ledger...");
            }
        } else {
            currentPage++;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.cancelAll();
        callTracker.enqueue(
                host.getApiService().listAuditEvents(
                        selectedEntityType,
                        null,
                        actionFilter.isEmpty() ? null : actionFilter,
                        currentPage,
                        PAGE_SIZE
                ),
                new CallTracker.ResultHandler<>() {
                    @Override
                    public void onResult(Response<AuditPageResponse> response) {
                        if (!isAdded()) {
                            return;
                        }
                        swipeRefresh.setRefreshing(false);
                        if (response.code() == 401) {
                            host.handleUnauthorized();
                            return;
                        }
                        if (response.isSuccessful() && response.body() != null) {
                            AuditPageResponse page = response.body();
                            if (reset) {
                                accumulated.clear();
                            }
                            if (page.events != null) {
                                accumulated.addAll(page.events);
                            }
                            adapter.submitList(new ArrayList<>(accumulated));
                            countLabel.setText("Showing " + accumulated.size() + " of " + page.totalElements + " audit events");
                            loadMoreButton.setVisibility(accumulated.size() < page.totalElements ? View.VISIBLE : View.GONE);
                            if (accumulated.isEmpty()) {
                                stateHelper.showEmpty("No Audit Events", "No audit events match the active filters.");
                            } else {
                                stateHelper.hide();
                            }
                        } else if (accumulated.isEmpty()) {
                            stateHelper.showError(ApiErrorParser.fromResponse(response), () -> loadEvents(true));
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
                            stateHelper.showError(ApiErrorParser.fromThrowable(t), () -> loadEvents(true));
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
