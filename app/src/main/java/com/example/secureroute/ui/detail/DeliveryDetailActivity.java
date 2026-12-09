package com.example.secureroute.ui.detail;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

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
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Response;

public class DeliveryDetailActivity extends AppCompatActivity {

    public static final String EXTRA_DELIVERY_ID = "extra_delivery_id";

    private TokenManager tokenManager;
    private ApiService apiService;
    private final CallTracker callTracker = new CallTracker();

    private String deliveryId;
    private DeliveryDto currentDelivery;
    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private View contentGroup;
    private TextView statusPill;
    private TextView trackingView;
    private TextView packageView;
    private TextView routeView;
    private TextView recipientView;
    private TextView agentView;
    private TextView outcomeView;
    private LinearLayout timelineContainer;

    private MaterialButton assignBtn;
    private MaterialButton pickedUpBtn;
    private MaterialButton inTransitBtn;
    private MaterialButton completeBtn;
    private MaterialButton failBtn;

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
        packageView = findViewById(R.id.delivery_detail_package);
        routeView = findViewById(R.id.delivery_detail_route);
        recipientView = findViewById(R.id.delivery_detail_recipient);
        agentView = findViewById(R.id.delivery_detail_agent);
        outcomeView = findViewById(R.id.delivery_detail_outcome);
        timelineContainer = findViewById(R.id.delivery_timeline_container);

        assignBtn = findViewById(R.id.btn_delivery_assign);
        pickedUpBtn = findViewById(R.id.btn_delivery_picked_up);
        inTransitBtn = findViewById(R.id.btn_delivery_in_transit);
        completeBtn = findViewById(R.id.btn_delivery_complete);
        failBtn = findViewById(R.id.btn_delivery_fail);

        back.setOnClickListener(v -> finish());
        swipeRefresh.setOnRefreshListener(this::loadDelivery);
        loadDelivery();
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
            outcomeView.setVisibility(View.VISIBLE);
            outcomeView.setBackgroundColor(ContextCompat.getColor(this, R.color.sr_success_bg));
            outcomeView.setTextColor(ContextCompat.getColor(this, R.color.sr_success));
            outcomeView.setText("Proof of Delivery: " + d.proofOfDelivery);
        } else if (d.failureReason != null && !d.failureReason.isEmpty()) {
            outcomeView.setVisibility(View.VISIBLE);
            outcomeView.setBackgroundColor(ContextCompat.getColor(this, R.color.sr_danger_bg));
            outcomeView.setTextColor(ContextCompat.getColor(this, R.color.sr_danger));
            outcomeView.setText("Failure Reason: " + d.failureReason);
        } else {
            outcomeView.setVisibility(View.GONE);
        }

        renderTimeline(d);
        bindActions(d);
    }

    private void renderTimeline(DeliveryDto d) {
        List<TimelineRenderer.Step> steps = new ArrayList<>();
        steps.add(new TimelineRenderer.Step("Delivery Queued", "Created by dispatcher", d.createdAt, true, false));
        steps.add(new TimelineRenderer.Step(
                "Courier Assigned",
                d.assignedAgentName != null ? "Assigned to " + d.assignedAgentName : "Awaiting assignment",
                d.assignedAt,
                d.assignedAt != null,
                false
        ));
        steps.add(new TimelineRenderer.Step(
                "Picked Up",
                d.pickedUpAt != null ? "Collected at pickup point" : "Not yet picked up",
                d.pickedUpAt,
                d.pickedUpAt != null,
                false
        ));
        steps.add(new TimelineRenderer.Step(
                "In Transit",
                d.inTransitAt != null ? "On the way to recipient" : "Not yet in transit",
                d.inTransitAt,
                d.inTransitAt != null,
                false
        ));

        if ("FAILED".equals(d.status)) {
            steps.add(new TimelineRenderer.Step(
                    "Delivery Failed",
                    d.failureReason != null ? d.failureReason : "Failure reported",
                    d.completedAt != null ? d.completedAt : d.updatedAt,
                    true,
                    true
            ));
        } else if ("CANCELLED".equals(d.status)) {
            steps.add(new TimelineRenderer.Step(
                    "Delivery Cancelled",
                    "Order was cancelled",
                    d.updatedAt,
                    true,
                    true
            ));
        } else {
            boolean done = "DELIVERED".equals(d.status);
            steps.add(new TimelineRenderer.Step(
                    "Delivered",
                    done && d.proofOfDelivery != null ? "Proof: " + d.proofOfDelivery : "Pending recipient sign-off",
                    d.completedAt,
                    done,
                    false
            ));
        }
        TimelineRenderer.render(timelineContainer, steps);
    }

    private void bindActions(DeliveryDto d) {
        String role = tokenManager.getRole();
        boolean isDispatcherOrAdmin = "DISPATCHER".equals(role) || "ADMIN".equals(role);
        boolean isAgentOrAdmin = "DELIVERY_AGENT".equals(role) || "ADMIN".equals(role);

        boolean canAssign = isDispatcherOrAdmin && "PENDING_ASSIGNMENT".equals(d.status);
        boolean canReassign = isDispatcherOrAdmin && ("ASSIGNED".equals(d.status) || "PICKED_UP".equals(d.status) || "IN_TRANSIT".equals(d.status));
        if (canAssign || canReassign) {
            assignBtn.setVisibility(View.VISIBLE);
            assignBtn.setText(canAssign ? "Assign Delivery Agent" : "Reassign Delivery Agent");
            assignBtn.setOnClickListener(v -> showAgentPicker(canAssign));
        } else {
            assignBtn.setVisibility(View.GONE);
        }

        boolean showPickedUp = isAgentOrAdmin && "ASSIGNED".equals(d.status);
        pickedUpBtn.setVisibility(showPickedUp ? View.VISIBLE : View.GONE);
        if (showPickedUp) {
            pickedUpBtn.setOnClickListener(v -> updateStatus("PICKED_UP"));
        }

        boolean showInTransit = isAgentOrAdmin && ("ASSIGNED".equals(d.status) || "PICKED_UP".equals(d.status));
        inTransitBtn.setVisibility(showInTransit ? View.VISIBLE : View.GONE);
        if (showInTransit) {
            inTransitBtn.setOnClickListener(v -> updateStatus("IN_TRANSIT"));
        }

        boolean showTerminal = isAgentOrAdmin && ("PICKED_UP".equals(d.status) || "IN_TRANSIT".equals(d.status));
        completeBtn.setVisibility(showTerminal ? View.VISIBLE : View.GONE);
        failBtn.setVisibility(showTerminal ? View.VISIBLE : View.GONE);
        if (showTerminal) {
            completeBtn.setOnClickListener(v -> showProofDialog());
            failBtn.setOnClickListener(v -> showFailureDialog());
        }
    }

    private void showAgentPicker(boolean initialAssign) {
        AgentPickerDialog.show(
                this,
                apiService,
                callTracker,
                initialAssign ? "Assign Agent" : "Reassign Agent",
                this::redirectUnauthorized,
                agent -> {
                    AssignDeliveryRequest req = new AssignDeliveryRequest(agent.id);
                    Call<DeliveryDto> call = initialAssign
                            ? apiService.assignDelivery(deliveryId, req)
                            : apiService.reassignDelivery(deliveryId, req);
                    executeMutation(call, (initialAssign ? "Assigned to " : "Reassigned to ") + agent.fullName);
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
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint("Proof of delivery (recipient name / OTP / note) *");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);
        TextInputEditText input = new TextInputEditText(this);
        layout.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Complete Delivery")
                .setView(layout)
                .setPositiveButton("Confirm Delivered", (d, w) -> {
                    String proof = input.getText() != null ? input.getText().toString().trim() : "";
                    if (proof.isEmpty()) {
                        Toast.makeText(this, "Proof of delivery is required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    executeMutation(
                            apiService.completeDelivery(deliveryId, new CompleteDeliveryRequest(proof)),
                            "Delivery completed"
                    );
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showFailureDialog() {
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint("Failure reason *");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);
        TextInputEditText input = new TextInputEditText(this);
        layout.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Report Failed Delivery")
                .setView(layout)
                .setPositiveButton("Submit Failure", (d, w) -> {
                    String reason = input.getText() != null ? input.getText().toString().trim() : "";
                    if (reason.isEmpty()) {
                        Toast.makeText(this, "Failure reason is required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    executeMutation(
                            apiService.failDelivery(deliveryId, new FailDeliveryRequest(reason)),
                            "Delivery marked as failed"
                    );
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void executeMutation(Call<DeliveryDto> call, String successMessage) {
        setActionsEnabled(false);
        callTracker.enqueue(call, new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<DeliveryDto> response) {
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
                    Toast.makeText(DeliveryDetailActivity.this, ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Throwable t) {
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
