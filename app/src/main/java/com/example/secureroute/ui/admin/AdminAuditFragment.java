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
import com.example.secureroute.util.ClipboardHelper;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.SearchDebounceHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;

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
    private SearchDebounceHelper searchDebounceHelper;
    private final Gson prettyGson = createPrettyAuditGson();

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

    public static Gson createPrettyAuditGson() {
        return new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    }

    @Nullable
    public static String formatSnapshotJson(@Nullable JsonElement element, @NonNull Gson gson) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        return gson.toJson(element);
    }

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

        searchDebounceHelper = SearchDebounceHelper.attach(searchInput, query -> {
            actionFilter = query;
            loadEvents(true);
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
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_audit_detail, null);

        TextView actionTv = dialogView.findViewById(R.id.audit_detail_action);
        TextView seqTv = dialogView.findViewById(R.id.audit_detail_seq);
        TextView timestampTv = dialogView.findViewById(R.id.audit_detail_timestamp);
        TextView eventIdTv = dialogView.findViewById(R.id.audit_detail_event_id);
        TextView corrIdTv = dialogView.findViewById(R.id.audit_detail_correlation_id);

        TextView actorRoleTv = dialogView.findViewById(R.id.audit_detail_actor_role);
        TextView actorIdTv = dialogView.findViewById(R.id.audit_detail_actor_id);
        TextView entityTv = dialogView.findViewById(R.id.audit_detail_entity);

        TextView beforeJsonTv = dialogView.findViewById(R.id.audit_detail_before_json);
        MaterialButton copyBeforeBtn = dialogView.findViewById(R.id.btn_copy_before_json);

        TextView afterJsonTv = dialogView.findViewById(R.id.audit_detail_after_json);
        MaterialButton copyAfterBtn = dialogView.findViewById(R.id.btn_copy_after_json);

        TextView prevHashTv = dialogView.findViewById(R.id.audit_detail_prev_hash);
        MaterialButton copyPrevHashBtn = dialogView.findViewById(R.id.btn_copy_prev_hash);

        TextView eventHashTv = dialogView.findViewById(R.id.audit_detail_event_hash);
        MaterialButton copyEventHashBtn = dialogView.findViewById(R.id.btn_copy_event_hash);

        // 1. Event Info
        actionTv.setText(ev.action != null ? ev.action : "AUDIT_EVENT");
        seqTv.setText("#" + ev.sequenceNumber);
        timestampTv.setText("Recorded: " + DateTimeHelper.formatFull(ev.eventTimestamp));
        eventIdTv.setText("Event ID: " + (ev.eventId != null ? ev.eventId : "—"));
        if (ev.correlationId != null && !ev.correlationId.isEmpty()) {
            corrIdTv.setVisibility(View.VISIBLE);
            corrIdTv.setText("Correlation ID: " + ev.correlationId);
        } else {
            corrIdTv.setVisibility(View.GONE);
        }

        // 2. Actor & Entity Info
        StatusStyleHelper.applyPill(actorRoleTv, ev.actorRole);
        actorIdTv.setText("Actor ID: " + (ev.actorId != null ? ev.actorId : "SYSTEM"));
        entityTv.setText("Entity: " + (ev.entityType != null ? ev.entityType : "—")
                + " / " + (ev.entityId != null ? ev.entityId : "—"));

        // 3. Before Snapshot
        String beforeJson = formatSnapshotJson(ev.previousValue, prettyGson);
        if (beforeJson == null) {
            beforeJsonTv.setText("No prior snapshot recorded (null)");
            beforeJsonTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_text_muted));
            copyBeforeBtn.setEnabled(false);
            copyBeforeBtn.setAlpha(0.45f);
        } else {
            beforeJsonTv.setText(beforeJson);
            beforeJsonTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_text_primary));
            copyBeforeBtn.setEnabled(true);
            copyBeforeBtn.setAlpha(1f);
            copyBeforeBtn.setOnClickListener(v ->
                    ClipboardHelper.copyText(requireContext(), "Before JSON", beforeJson));
        }

        // 4. After Snapshot
        String afterJson = formatSnapshotJson(ev.newValue, prettyGson);
        if (afterJson == null) {
            afterJsonTv.setText("No after snapshot recorded (null)");
            afterJsonTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_text_muted));
            copyAfterBtn.setEnabled(false);
            copyAfterBtn.setAlpha(0.45f);
        } else {
            afterJsonTv.setText(afterJson);
            afterJsonTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_text_primary));
            copyAfterBtn.setEnabled(true);
            copyAfterBtn.setAlpha(1f);
            copyAfterBtn.setOnClickListener(v ->
                    ClipboardHelper.copyText(requireContext(), "After JSON", afterJson));
        }

        // 5. Previous Hash
        String prevHash = ev.prevHash != null && !ev.prevHash.isEmpty() ? ev.prevHash : null;
        if (prevHash == null) {
            prevHashTv.setText("GENESIS (null)");
            prevHashTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_text_muted));
            copyPrevHashBtn.setEnabled(false);
            copyPrevHashBtn.setAlpha(0.45f);
        } else {
            prevHashTv.setText(prevHash);
            prevHashTv.setTextColor(ContextCompat.getColor(requireContext(), R.color.sr_text_primary));
            copyPrevHashBtn.setEnabled(true);
            copyPrevHashBtn.setAlpha(1f);
            copyPrevHashBtn.setOnClickListener(v ->
                    ClipboardHelper.copyText(requireContext(), "Previous Hash", prevHash));
        }

        // 6. Event Hash
        String eventHash = ev.eventHash != null && !ev.eventHash.isEmpty() ? ev.eventHash : null;
        if (eventHash == null) {
            eventHashTv.setText("Unavailable");
            copyEventHashBtn.setEnabled(false);
            copyEventHashBtn.setAlpha(0.45f);
        } else {
            eventHashTv.setText(eventHash);
            copyEventHashBtn.setEnabled(true);
            copyEventHashBtn.setAlpha(1f);
            copyEventHashBtn.setOnClickListener(v ->
                    ClipboardHelper.copyText(requireContext(), "Event Hash", eventHash));
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Audit Event #" + ev.sequenceNumber)
                .setView(dialogView)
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
        if (searchDebounceHelper != null) {
            searchDebounceHelper.cancel();
            searchDebounceHelper = null;
        }
        callTracker.dispose();
    }
}
