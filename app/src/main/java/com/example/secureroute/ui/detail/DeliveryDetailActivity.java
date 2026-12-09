package com.example.secureroute.ui.detail;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.secureroute.R;
import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.model.DeliveryModels.AssignDeliveryRequest;
import com.example.secureroute.data.model.DeliveryModels.CompleteDeliveryRequest;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.data.model.DeliveryModels.FailDeliveryRequest;
import com.example.secureroute.data.model.DeliveryModels.UpdateDeliveryStatusRequest;
import com.example.secureroute.data.remote.ApiClient;
import com.example.secureroute.data.remote.ApiService;
import com.example.secureroute.ui.LoginActivity;
import com.example.secureroute.ui.common.AgentPickerDialog;
import com.example.secureroute.ui.common.TimelineRenderer;
import com.example.secureroute.ui.common.TimelineRenderer.StepState;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.ClipboardHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Response;

public class DeliveryDetailActivity extends AppCompatActivity {

    public static final String EXTRA_DELIVERY_ID = "extra_delivery_id";

    private static final String[] QUICK_FAILURE_REASONS = {
            "Recipient unavailable",
            "Incorrect or incomplete address",
            "Refused by recipient",
            "Damaged package",
            "Access restricted"
    };

    private TokenManager tokenManager;
    private ApiService apiService;
    private final CallTracker callTracker = new CallTracker();

    private String deliveryId;
    private DeliveryDto currentDelivery;
    private boolean isMutationInFlight = false;

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private View contentGroup;
    private TextView statusPill;
    private TextView trackingView;
    private MaterialButton copyTrackingBtn;
    private TextView packageView;
    private TextView routeView;
    private TextView recipientView;
    private TextView agentView;
    private MaterialCardView outcomeCard;
    private TextView outcomeView;
    private LinearLayout timelineContainer;
    private LinearProgressIndicator actionProgress;
    private TextView readonlyNotice;

    private MaterialButton assignBtn;
    private TextView assignHint;
    private MaterialButton pickedUpBtn;
    private TextView pickedUpHint;
    private MaterialButton inTransitBtn;
    private TextView inTransitHint;
    private MaterialButton completeBtn;
    private TextView completeHint;
    private MaterialButton failBtn;
    private TextView failHint;

    public static boolean isAgentAllowedToAct(DeliveryDto delivery, String role, String callerUserId) {
        if (delivery == null || role == null) {
            return false;
        }
        if ("ADMIN".equals(role)) {
            return true;
        }
        if ("DELIVERY_AGENT".equals(role)) {
            return callerUserId != null
                    && !callerUserId.isEmpty()
                    && callerUserId.equals(delivery.assignedAgentId);
        }
        return false;
    }

    public static String validateRequiredInput(String raw, String emptyMessage) {
        if (raw == null || raw.trim().isEmpty()) {
            return emptyMessage;
        }
        return null;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_delivery_detail);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.delivery_detail_root), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        deliveryId = getIntent().getStringExtra(EXTRA_DELIVERY_ID);
        if (deliveryId == null || deliveryId.isEmpty()) {
            finish();
            return;
        }

        tokenManager = new TokenManager(this);
        apiService = ApiClient.create(tokenManager);

        ImageButton back = findViewById(R.id.delivery_detail_back);
        swipeRefresh = findViewById(R.id.delivery_detail_swipe);
        stateHelper = new ViewStateHelper(findViewById(R.id.delivery_detail_root));
        contentGroup = findViewById(R.id.delivery_detail_content);
        statusPill = findViewById(R.id.delivery_detail_status_pill);
        trackingView = findViewById(R.id.delivery_detail_tracking);
        copyTrackingBtn = findViewById(R.id.btn_delivery_copy_tracking);
        packageView = findViewById(R.id.delivery_detail_package);
        routeView = findViewById(R.id.delivery_detail_route);
        recipientView = findViewById(R.id.delivery_detail_recipient);
        agentView = findViewById(R.id.delivery_detail_agent);
        outcomeCard = findViewById(R.id.delivery_detail_outcome_card);
        outcomeView = findViewById(R.id.delivery_detail_outcome);
        timelineContainer = findViewById(R.id.delivery_timeline_container);
        actionProgress = findViewById(R.id.delivery_action_progress);
        readonlyNotice = findViewById(R.id.delivery_action_readonly_notice);

        assignBtn = findViewById(R.id.btn_delivery_assign);
        assignHint = findViewById(R.id.hint_delivery_assign);
        pickedUpBtn = findViewById(R.id.btn_delivery_picked_up);
        pickedUpHint = findViewById(R.id.hint_delivery_picked_up);
        inTransitBtn = findViewById(R.id.btn_delivery_in_transit);
        inTransitHint = findViewById(R.id.hint_delivery_in_transit);
        completeBtn = findViewById(R.id.btn_delivery_complete);
        completeHint = findViewById(R.id.hint_delivery_complete);
        failBtn = findViewById(R.id.btn_delivery_fail);
        failHint = findViewById(R.id.hint_delivery_fail);

        back.setOnClickListener(v -> finish());
        swipeRefresh.setOnRefreshListener(this::loadDelivery);
        loadDelivery();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (!isMutationInFlight) {
            loadDelivery();
        }
    }

    private void loadDelivery() {
        if (currentDelivery == null) {
            stateHelper.showLoading("Loading delivery details...");
            contentGroup.setVisibility(View.GONE);
        }
        callTracker.enqueue(apiService.getDelivery(deliveryId), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<DeliveryDto> response) {
                swipeRefresh.setRefreshing(false);
                if (response.code() == 401) {
                    redirectUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    currentDelivery = response.body();
                    stateHelper.hide();
                    contentGroup.setVisibility(View.VISIBLE);
                    bindDelivery(currentDelivery);
                } else if (currentDelivery == null) {
                    stateHelper.showError(ApiErrorParser.fromResponse(response), DeliveryDetailActivity.this::loadDelivery);
                } else {
                    Toast.makeText(DeliveryDetailActivity.this, ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Throwable t) {
                swipeRefresh.setRefreshing(false);
                if (currentDelivery == null) {
                    stateHelper.showError(ApiErrorParser.fromThrowable(t), DeliveryDetailActivity.this::loadDelivery);
                } else {
                    Toast.makeText(DeliveryDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void bindDelivery(DeliveryDto d) {
        StatusStyleHelper.applyPill(statusPill, d.status);
        trackingView.setText(d.trackingCode);
        copyTrackingBtn.setOnClickListener(v ->
                ClipboardHelper.copyText(this, "Tracking Code", d.trackingCode));

        String pkg = d.packageDescription != null ? d.packageDescription : "Logistics Package";
        String wt = d.weightKg != null ? " (" + d.weightKg.stripTrailingZeros().toPlainString() + " kg)" : "";
        packageView.setText(pkg + wt);

        routeView.setText("Pickup: " + d.pickupAddress + "\n\nDrop-off: " + d.deliveryAddress);
        StringBuilder rec = new StringBuilder("Recipient: " + d.recipientName + " (" + d.recipientPhone + ")");
        if (d.notes != null && !d.notes.isEmpty()) {
            rec.append("\nNotes: ").append(d.notes);
        }
        recipientView.setText(rec.toString());

        agentView.setText(d.assignedAgentName != null
                ? "Assigned Courier: " + d.assignedAgentName
                : "Assigned Courier: Unassigned");

        if (d.proofOfDelivery != null && !d.proofOfDelivery.isEmpty()) {
            outcomeCard.setVisibility(View.VISIBLE);
            outcomeCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.sr_success_bg));
            outcomeCard.setStrokeColor(ContextCompat.getColor(this, R.color.sr_success));
            outcomeView.setTextColor(ContextCompat.getColor(this, R.color.sr_success));
            outcomeView.setText("Delivered — Proof: " + d.proofOfDelivery);
        } else if (d.failureReason != null && !d.failureReason.isEmpty()) {
            outcomeCard.setVisibility(View.VISIBLE);
            outcomeCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.sr_danger_bg));
            outcomeCard.setStrokeColor(ContextCompat.getColor(this, R.color.sr_danger));
            outcomeView.setTextColor(ContextCompat.getColor(this, R.color.sr_danger));
            outcomeView.setText("Delivery Failed — Reason: " + d.failureReason);
        } else {
            outcomeCard.setVisibility(View.GONE);
        }

        renderTimeline(d);
        bindActions(d);
    }

    private void renderTimeline(DeliveryDto d) {
        List<TimelineRenderer.Step> steps = new ArrayList<>();
        String status = d.status != null ? d.status : "";
        boolean isFailed = "FAILED".equals(status);
        boolean isCancelled = "CANCELLED".equals(status);
        boolean isDelivered = "DELIVERED".equals(status);

        steps.add(new TimelineRenderer.Step(
                "Delivery Queued",
                "Created by dispatch",
                d.createdAt,
                "PENDING_ASSIGNMENT".equals(status) ? StepState.CURRENT : StepState.COMPLETED
        ));

        boolean assignedReached = d.assignedAt != null || "ASSIGNED".equals(status)
                || "PICKED_UP".equals(status) || "IN_TRANSIT".equals(status) || isDelivered;
        if (assignedReached || (!isFailed && !isCancelled)) {
            StepState assignedState;
            if ("ASSIGNED".equals(status)) {
                assignedState = StepState.CURRENT;
            } else if (d.assignedAt != null || "PICKED_UP".equals(status) || "IN_TRANSIT".equals(status) || isDelivered) {
                assignedState = StepState.COMPLETED;
            } else {
                assignedState = StepState.UPCOMING;
            }
            steps.add(new TimelineRenderer.Step(
                    "Courier Assigned",
                    d.assignedAgentName != null ? "Assigned to " + d.assignedAgentName : "Awaiting assignment",
                    d.assignedAt,
                    assignedState
            ));
        }

        boolean pickedUpReached = d.pickedUpAt != null || "PICKED_UP".equals(status)
                || "IN_TRANSIT".equals(status) || isDelivered;
        if (pickedUpReached || (!isFailed && !isCancelled)) {
            StepState pickedState;
            if ("PICKED_UP".equals(status)) {
                pickedState = StepState.CURRENT;
            } else if (d.pickedUpAt != null || "IN_TRANSIT".equals(status) || isDelivered) {
                pickedState = StepState.COMPLETED;
            } else {
                pickedState = StepState.UPCOMING;
            }
            steps.add(new TimelineRenderer.Step(
                    "Picked Up",
                    d.pickedUpAt != null ? "Collected at pickup point" : "Not yet picked up",
                    d.pickedUpAt,
                    pickedState
            ));
        }

        boolean transitReached = d.inTransitAt != null || "IN_TRANSIT".equals(status) || isDelivered;
        if (transitReached || (!isFailed && !isCancelled)) {
            StepState transitState;
            if ("IN_TRANSIT".equals(status)) {
                transitState = StepState.CURRENT;
            } else if (d.inTransitAt != null || isDelivered) {
                transitState = StepState.COMPLETED;
            } else {
                transitState = StepState.UPCOMING;
            }
            steps.add(new TimelineRenderer.Step(
                    "In Transit",
                    d.inTransitAt != null ? "On the way to recipient" : "Not yet in transit",
                    d.inTransitAt,
                    transitState
            ));
        }

        if (isFailed) {
            steps.add(new TimelineRenderer.Step(
                    "Delivery Failed",
                    d.failureReason != null && !d.failureReason.isEmpty() ? d.failureReason : "Failure reported",
                    d.completedAt != null ? d.completedAt : d.updatedAt,
                    StepState.TERMINAL_ERROR
            ));
        } else if (isCancelled) {
            steps.add(new TimelineRenderer.Step(
                    "Delivery Cancelled",
                    "Order was cancelled",
                    d.updatedAt,
                    StepState.TERMINAL_ERROR
            ));
        } else {
            steps.add(new TimelineRenderer.Step(
                    "Delivered",
                    isDelivered && d.proofOfDelivery != null ? "Proof: " + d.proofOfDelivery : "Pending recipient handoff",
                    isDelivered ? d.completedAt : null,
                    isDelivered ? StepState.CURRENT : StepState.UPCOMING
            ));
        }
        TimelineRenderer.render(timelineContainer, steps);
    }

    private void bindActions(DeliveryDto d) {
        String role = tokenManager.getRole();
        String callerId = tokenManager.getUserId();
        boolean isDispatcherOrAdmin = "DISPATCHER".equals(role) || "ADMIN".equals(role);
        boolean isAgentAllowed = isAgentAllowedToAct(d, role, callerId);

        if ("DELIVERY_AGENT".equals(role) && !isAgentAllowed
                && ("ASSIGNED".equals(d.status) || "PICKED_UP".equals(d.status) || "IN_TRANSIT".equals(d.status))) {
            readonlyNotice.setVisibility(View.VISIBLE);
        } else {
            readonlyNotice.setVisibility(View.GONE);
        }

        boolean canAssign = isDispatcherOrAdmin && "PENDING_ASSIGNMENT".equals(d.status);
        boolean canReassign = isDispatcherOrAdmin && ("ASSIGNED".equals(d.status) || "PICKED_UP".equals(d.status) || "IN_TRANSIT".equals(d.status));
        int assignVis = (canAssign || canReassign) ? View.VISIBLE : View.GONE;
        assignBtn.setVisibility(assignVis);
        assignHint.setVisibility(assignVis);
        if (canAssign || canReassign) {
            assignBtn.setText(canAssign ? "Assign Delivery Agent" : "Reassign Delivery Agent");
            assignBtn.setOnClickListener(v -> showAgentPicker(canAssign));
        }

        boolean showPickedUp = isAgentAllowed && "ASSIGNED".equals(d.status);
        pickedUpBtn.setVisibility(showPickedUp ? View.VISIBLE : View.GONE);
        pickedUpHint.setVisibility(showPickedUp ? View.VISIBLE : View.GONE);
        if (showPickedUp) {
            pickedUpBtn.setOnClickListener(v -> confirmStatusTransition(
                    "Confirm Package Pickup",
                    "Confirm you have collected " + d.trackingCode + " from:\n" + d.pickupAddress,
                    "Mark Picked Up",
                    "PICKED_UP"
            ));
        }

        boolean showInTransit = isAgentAllowed && ("ASSIGNED".equals(d.status) || "PICKED_UP".equals(d.status));
        inTransitBtn.setVisibility(showInTransit ? View.VISIBLE : View.GONE);
        inTransitHint.setVisibility(showInTransit ? View.VISIBLE : View.GONE);
        if (showInTransit) {
            inTransitBtn.setOnClickListener(v -> confirmStatusTransition(
                    "Confirm Out For Delivery",
                    "Mark " + d.trackingCode + " as In Transit to:\n" + d.deliveryAddress,
                    "Mark In Transit",
                    "IN_TRANSIT"
            ));
        }

        boolean showTerminal = isAgentAllowed && ("PICKED_UP".equals(d.status) || "IN_TRANSIT".equals(d.status));
        int termVis = showTerminal ? View.VISIBLE : View.GONE;
        completeBtn.setVisibility(termVis);
        completeHint.setVisibility(termVis);
        failBtn.setVisibility(termVis);
        failHint.setVisibility(termVis);
        if (showTerminal) {
            completeBtn.setOnClickListener(v -> showProofDialog());
            failBtn.setOnClickListener(v -> showFailureDialog());
        }
    }

    private void confirmStatusTransition(String title, String message, String confirmLabel, String targetStatus) {
        if (isMutationInFlight) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(confirmLabel, (d, w) -> updateStatus(targetStatus))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAgentPicker(boolean initialAssign) {
        if (isMutationInFlight) {
            return;
        }
        isMutationInFlight = true;
        setActionsEnabled(false);
        AgentPickerDialog.show(
                this,
                apiService,
                callTracker,
                initialAssign ? "Assign Agent" : "Reassign Agent",
                () -> {
                    isMutationInFlight = false;
                    setActionsEnabled(true);
                    redirectUnauthorized();
                },
                agent -> {
                    isMutationInFlight = false;
                    AssignDeliveryRequest req = new AssignDeliveryRequest(agent.id);
                    Call<DeliveryDto> call = initialAssign
                            ? apiService.assignDelivery(deliveryId, req)
                            : apiService.reassignDelivery(deliveryId, req);
                    executeMutation(call, (initialAssign ? "Assigned to " : "Reassigned to ") + agent.fullName);
                },
                () -> {
                    isMutationInFlight = false;
                    setActionsEnabled(true);
                }
        );
    }

    private void updateStatus(String status) {
        executeMutation(
                apiService.updateDeliveryStatus(deliveryId, new UpdateDeliveryStatusRequest(status)),
                "Status updated to " + StatusStyleHelper.resolve(status).label
        );
    }

    private void showProofDialog() {
        if (isMutationInFlight) {
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_delivery_input, null);
        TextView helper = view.findViewById(R.id.dialog_delivery_helper);
        TextInputLayout layout = view.findViewById(R.id.dialog_delivery_input_layout);
        TextInputEditText input = view.findViewById(R.id.dialog_delivery_input_edit);

        helper.setText("Enter proof of recipient handoff before marking " + currentDelivery.trackingCode + " as delivered.");
        layout.setHint("Proof of delivery (recipient name, OTP, or note) *");
        attachClearErrorWatcher(layout, input);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Complete Delivery")
                .setView(view)
                .setPositiveButton("Confirm Delivered", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (isMutationInFlight) {
                return;
            }
            String proof = input.getText() != null ? input.getText().toString().trim() : "";
            String validationError = validateRequiredInput(proof, "Proof of delivery is required");
            if (validationError != null) {
                layout.setError(validationError);
                input.requestFocus();
                return;
            }
            dialog.dismiss();
            executeMutation(
                    apiService.completeDelivery(deliveryId, new CompleteDeliveryRequest(proof)),
                    "Delivery completed"
            );
        }));
        dialog.show();
    }

    private void showFailureDialog() {
        if (isMutationInFlight) {
            return;
        }
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_delivery_input, null);
        TextView helper = view.findViewById(R.id.dialog_delivery_helper);
        TextView chipsLabel = view.findViewById(R.id.dialog_delivery_chips_label);
        ChipGroup chipGroup = view.findViewById(R.id.dialog_delivery_chip_group);
        TextInputLayout layout = view.findViewById(R.id.dialog_delivery_input_layout);
        TextInputEditText input = view.findViewById(R.id.dialog_delivery_input_edit);

        helper.setText("Select a common reason or enter details for why " + currentDelivery.trackingCode + " could not be delivered.");
        chipsLabel.setVisibility(View.VISIBLE);
        chipGroup.setVisibility(View.VISIBLE);
        layout.setHint("Failure reason *");
        attachClearErrorWatcher(layout, input);

        for (String quickReason : QUICK_FAILURE_REASONS) {
            Chip chip = new Chip(this);
            chip.setId(View.generateViewId());
            chip.setText(quickReason);
            chip.setCheckable(true);
            chip.setOnClickListener(v -> {
                input.setText(quickReason);
                if (input.getText() != null) {
                    input.setSelection(input.getText().length());
                }
                layout.setError(null);
            });
            chipGroup.addView(chip);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Report Failed Delivery")
                .setView(view)
                .setPositiveButton("Submit Failure", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (isMutationInFlight) {
                return;
            }
            String reason = input.getText() != null ? input.getText().toString().trim() : "";
            String validationError = validateRequiredInput(reason, "Failure reason is required");
            if (validationError != null) {
                layout.setError(validationError);
                input.requestFocus();
                return;
            }
            dialog.dismiss();
            executeMutation(
                    apiService.failDelivery(deliveryId, new FailDeliveryRequest(reason)),
                    "Delivery marked as failed"
            );
        }));
        dialog.show();
    }

    private static void attachClearErrorWatcher(TextInputLayout layout, TextInputEditText input) {
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (s != null && !s.toString().trim().isEmpty()) {
                    layout.setError(null);
                }
            }
        });
    }

    private void executeMutation(Call<DeliveryDto> call, String successMessage) {
        if (isMutationInFlight) {
            return;
        }
        isMutationInFlight = true;
        setActionsEnabled(false);
        actionProgress.setVisibility(View.VISIBLE);
        callTracker.enqueue(call, new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<DeliveryDto> response) {
                isMutationInFlight = false;
                actionProgress.setVisibility(View.GONE);
                setActionsEnabled(true);
                if (response.code() == 401) {
                    redirectUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    currentDelivery = response.body();
                    bindDelivery(currentDelivery);
                    setResult(RESULT_OK);
                    Toast.makeText(DeliveryDetailActivity.this, successMessage, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(DeliveryDetailActivity.this, ApiErrorParser.fromResponse(response), Toast.LENGTH_LONG).show();
                    loadDelivery();
                }
            }

            @Override
            public void onFailure(Throwable t) {
                isMutationInFlight = false;
                actionProgress.setVisibility(View.GONE);
                setActionsEnabled(true);
                Toast.makeText(DeliveryDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setActionsEnabled(boolean enabled) {
        assignBtn.setEnabled(enabled);
        pickedUpBtn.setEnabled(enabled);
        inTransitBtn.setEnabled(enabled);
        completeBtn.setEnabled(enabled);
        failBtn.setEnabled(enabled);
    }

    private void redirectUnauthorized() {
        tokenManager.clear();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        callTracker.dispose();
    }
}
