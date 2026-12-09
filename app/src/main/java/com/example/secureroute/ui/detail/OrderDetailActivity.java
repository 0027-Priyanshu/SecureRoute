package com.example.secureroute.ui.detail;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
import com.example.secureroute.data.model.DeliveryModels.CreateDeliveryRequest;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.data.model.OrderModels.CancelOrderRequest;
import com.example.secureroute.data.model.OrderModels.DeliverySummaryDto;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.remote.ApiClient;
import com.example.secureroute.data.remote.ApiService;
import com.example.secureroute.ui.LoginActivity;
import com.example.secureroute.ui.common.AgentPickerDialog;
import com.example.secureroute.ui.common.TimelineRenderer;
import com.example.secureroute.ui.common.TimelineRenderer.StepState;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.order.CreateOrderActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.ClipboardHelper;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Response;

public class OrderDetailActivity extends AppCompatActivity {

    public static final String EXTRA_ORDER_ID = "extra_order_id";

    private TokenManager tokenManager;
    private ApiService apiService;
    private final CallTracker callTracker = new CallTracker();

    private String orderId;
    private OrderDto currentOrder;
    private boolean isActionInFlight = false;

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private View contentGroup;
    private TextView statusPill;
    private MaterialCardView stageCard;
    private TextView stageTitle;
    private TextView stageSubtitle;
    private TextView trackingView;
    private MaterialButton copyTrackingBtn;
    private TextView packageView;
    private TextView notesView;
    private TextView customerView;
    private TextView routeView;
    private TextView recipientView;
    private TextView courierView;
    private LinearLayout timelineContainer;
    private MaterialButton dispatchAssignBtn;
    private MaterialButton openDeliveryBtn;
    private MaterialButton editBtn;
    private MaterialButton cancelBtn;

    private final ActivityResultLauncher<Intent> childLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    setResult(RESULT_OK);
                }
                loadOrder();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_order_detail);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.order_detail_root), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        orderId = getIntent().getStringExtra(EXTRA_ORDER_ID);
        if (orderId == null || orderId.isEmpty()) {
            finish();
            return;
        }

        tokenManager = new TokenManager(this);
        apiService = ApiClient.create(tokenManager);

        ImageButton back = findViewById(R.id.order_detail_back);
        swipeRefresh = findViewById(R.id.order_detail_swipe);
        stateHelper = new ViewStateHelper(findViewById(R.id.order_detail_root));
        contentGroup = findViewById(R.id.order_detail_content);
        statusPill = findViewById(R.id.order_detail_status_pill);
        stageCard = findViewById(R.id.order_detail_stage_card);
        stageTitle = findViewById(R.id.order_detail_stage_title);
        stageSubtitle = findViewById(R.id.order_detail_stage_subtitle);
        trackingView = findViewById(R.id.order_detail_tracking);
        copyTrackingBtn = findViewById(R.id.btn_order_copy_tracking);
        packageView = findViewById(R.id.order_detail_package);
        notesView = findViewById(R.id.order_detail_notes);
        customerView = findViewById(R.id.order_detail_customer);
        routeView = findViewById(R.id.order_detail_route);
        recipientView = findViewById(R.id.order_detail_recipient);
        courierView = findViewById(R.id.order_detail_courier);
        timelineContainer = findViewById(R.id.order_timeline_container);
        dispatchAssignBtn = findViewById(R.id.btn_order_dispatch_assign);
        openDeliveryBtn = findViewById(R.id.btn_order_open_delivery);
        editBtn = findViewById(R.id.btn_order_edit);
        cancelBtn = findViewById(R.id.btn_order_cancel);

        back.setOnClickListener(v -> finish());
        swipeRefresh.setOnRefreshListener(this::loadOrder);
        loadOrder();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (!isActionInFlight) {
            loadOrder();
        }
    }

    private void loadOrder() {
        if (currentOrder == null) {
            stateHelper.showLoading("Loading order details...");
            contentGroup.setVisibility(View.GONE);
        }
        callTracker.enqueue(apiService.getOrder(orderId), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<OrderDto> response) {
                swipeRefresh.setRefreshing(false);
                if (response.code() == 401) {
                    redirectUnauthorized();
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    currentOrder = response.body();
                    stateHelper.hide();
                    contentGroup.setVisibility(View.VISIBLE);
                    bindOrder(currentOrder);
                } else {
                    if (currentOrder == null) {
                        stateHelper.showError(ApiErrorParser.fromResponse(response), OrderDetailActivity.this::loadOrder);
                    } else {
                        Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                    }
                }
            }

            @Override
            public void onFailure(Throwable t) {
                swipeRefresh.setRefreshing(false);
                if (currentOrder == null) {
                    stateHelper.showError(ApiErrorParser.fromThrowable(t), OrderDetailActivity.this::loadOrder);
                } else {
                    Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void bindOrder(OrderDto o) {
        StatusStyleHelper.applyPill(statusPill, o.status);
        trackingView.setText(o.trackingCode);
        copyTrackingBtn.setOnClickListener(v ->
                ClipboardHelper.copyText(this, "Tracking Code", o.trackingCode));

        String weight = o.weightKg != null ? o.weightKg.stripTrailingZeros().toPlainString() + " kg" : "—";
        packageView.setText(o.packageDescription + " (" + weight + ")");
        if (o.notes != null && !o.notes.isEmpty()) {
            notesView.setVisibility(View.VISIBLE);
            notesView.setText("Notes: " + o.notes);
        } else {
            notesView.setVisibility(View.GONE);
        }
        customerView.setText("Customer: " + o.customerEmail + " • Created " + DateTimeHelper.formatFull(o.createdAt));
        routeView.setText("Pickup: " + o.pickupAddress + "\n\nDrop-off: " + o.deliveryAddress);
        recipientView.setText("Recipient: " + o.recipientName + " (" + o.recipientPhone + ")");

        if (o.delivery != null && o.delivery.assignedAgentName != null && !o.delivery.assignedAgentName.isEmpty()) {
            courierView.setVisibility(View.VISIBLE);
            courierView.setText("Assigned Courier: " + o.delivery.assignedAgentName);
        } else if (o.delivery != null && !"CANCELLED".equals(o.status)) {
            courierView.setVisibility(View.VISIBLE);
            courierView.setText("Assigned Courier: Pending assignment");
        } else {
            courierView.setVisibility(View.GONE);
        }

        bindStageBanner(o);
        TimelineRenderer.render(timelineContainer, buildTimelineSteps(o));
        bindActions(o);
    }

    private void bindStageBanner(OrderDto o) {
        DeliverySummaryDto d = o.delivery;
        String deliveryStatus = d != null && d.status != null ? d.status : "";
        boolean isCancelled = "CANCELLED".equals(o.status) || "CANCELLED".equals(deliveryStatus);
        boolean isFailed = "FAILED".equals(deliveryStatus);
        boolean isDelivered = "DELIVERED".equals(o.status) || "DELIVERED".equals(deliveryStatus);

        int bgRes;
        int strokeRes;
        int titleColorRes;
        int subtitleColorRes = R.color.sr_text_primary;

        if (isCancelled) {
            bgRes = R.color.sr_danger_bg;
            strokeRes = R.color.sr_danger;
            titleColorRes = R.color.sr_danger;
            subtitleColorRes = R.color.sr_danger;
            stageTitle.setText("Order Cancelled");
            stageSubtitle.setText(o.notes != null && !o.notes.isEmpty()
                    ? o.notes
                    : "This order was cancelled and will not be dispatched.");
        } else if (isFailed) {
            bgRes = R.color.sr_danger_bg;
            strokeRes = R.color.sr_danger;
            titleColorRes = R.color.sr_danger;
            subtitleColorRes = R.color.sr_danger;
            stageTitle.setText("Delivery Attempt Failed");
            stageSubtitle.setText(d.failureReason != null && !d.failureReason.isEmpty()
                    ? "Failure Reason: " + d.failureReason
                    : "The courier reported an unsuccessful delivery attempt.");
        } else if (isDelivered) {
            bgRes = R.color.sr_success_bg;
            strokeRes = R.color.sr_success;
            titleColorRes = R.color.sr_success;
            subtitleColorRes = R.color.sr_success;
            stageTitle.setText("Package Delivered");
            StringBuilder sub = new StringBuilder();
            if (d != null && d.proofOfDelivery != null && !d.proofOfDelivery.isEmpty()) {
                sub.append("Proof of Delivery: ").append(d.proofOfDelivery);
            } else {
                sub.append("Delivery completed.");
            }
            if (d != null && d.completedAt != null) {
                sub.append("\nCompleted: ").append(DateTimeHelper.formatFull(d.completedAt));
            }
            stageSubtitle.setText(sub.toString());
        } else if ("IN_TRANSIT".equals(deliveryStatus)) {
            bgRes = R.color.sr_purple_bg;
            strokeRes = R.color.sr_purple;
            titleColorRes = R.color.sr_purple;
            stageTitle.setText("Current Milestone: In Transit");
            stageSubtitle.setText(d.assignedAgentName != null
                    ? d.assignedAgentName + " is on the way to the recipient."
                    : "Package is on the way to the recipient.");
        } else if ("PICKED_UP".equals(deliveryStatus)) {
            bgRes = R.color.sr_secondary_container;
            strokeRes = R.color.sr_secondary;
            titleColorRes = R.color.sr_secondary;
            stageTitle.setText("Current Milestone: Picked Up");
            stageSubtitle.setText(d.assignedAgentName != null
                    ? d.assignedAgentName + " collected the package from pickup."
                    : "Package has been collected from the pickup point.");
        } else if ("ASSIGNED".equals(deliveryStatus)) {
            bgRes = R.color.sr_info_bg;
            strokeRes = R.color.sr_info;
            titleColorRes = R.color.sr_info;
            stageTitle.setText("Current Milestone: Courier Assigned");
            stageSubtitle.setText(d.assignedAgentName != null
                    ? "Assigned to " + d.assignedAgentName + ". Waiting for pickup."
                    : "Courier assigned and preparing for pickup.");
        } else if (d != null || "CONFIRMED".equals(o.status)) {
            bgRes = R.color.sr_warning_bg;
            strokeRes = R.color.sr_warning;
            titleColorRes = R.color.sr_warning;
            stageTitle.setText("Current Milestone: Queued for Dispatch");
            stageSubtitle.setText("Order confirmed and awaiting courier assignment.");
        } else {
            bgRes = R.color.sr_info_bg;
            strokeRes = R.color.sr_info;
            titleColorRes = R.color.sr_info;
            stageTitle.setText("Current Milestone: Order Created");
            stageSubtitle.setText("Awaiting dispatcher review and delivery scheduling.");
        }

        stageCard.setCardBackgroundColor(ContextCompat.getColor(this, bgRes));
        stageCard.setStrokeColor(ContextCompat.getColor(this, strokeRes));
        stageTitle.setTextColor(ContextCompat.getColor(this, titleColorRes));
        stageSubtitle.setTextColor(ContextCompat.getColor(this, subtitleColorRes));
    }

    public static List<TimelineRenderer.Step> buildTimelineSteps(OrderDto o) {
        List<TimelineRenderer.Step> steps = new ArrayList<>();
        if (o == null) {
            return steps;
        }
        DeliverySummaryDto d = o.delivery;
        String orderStatus = o.status != null ? o.status : "";
        String deliveryStatus = d != null && d.status != null ? d.status : "";

        boolean isCancelled = "CANCELLED".equals(orderStatus) || "CANCELLED".equals(deliveryStatus);
        boolean isFailed = "FAILED".equals(deliveryStatus);
        boolean isDelivered = "DELIVERED".equals(orderStatus) || "DELIVERED".equals(deliveryStatus);
        boolean isTerminalStop = isCancelled || isFailed;

        boolean hasDelivery = d != null;
        boolean confirmedReached = hasDelivery || "CONFIRMED".equals(orderStatus)
                || "IN_DELIVERY".equals(orderStatus) || isDelivered;
        boolean assignedReached = hasDelivery && (d.assignedAt != null
                || "ASSIGNED".equals(deliveryStatus)
                || "PICKED_UP".equals(deliveryStatus)
                || "IN_TRANSIT".equals(deliveryStatus)
                || isDelivered);
        boolean pickedUpReached = hasDelivery && (d.pickedUpAt != null
                || "PICKED_UP".equals(deliveryStatus)
                || "IN_TRANSIT".equals(deliveryStatus)
                || isDelivered);
        boolean inTransitReached = hasDelivery && (d.inTransitAt != null
                || "IN_TRANSIT".equals(deliveryStatus)
                || isDelivered);

        // 1. Order Created
        StepState createdState = (!isTerminalStop && !confirmedReached && "CREATED".equals(orderStatus))
                ? StepState.CURRENT
                : StepState.COMPLETED;
        steps.add(new TimelineRenderer.Step(
                "Order Created",
                "Submitted by " + o.customerEmail,
                o.createdAt,
                createdState
        ));

        // 2. Confirmed & Queued for Dispatch
        if (!isTerminalStop || confirmedReached) {
            boolean confirmedCurrent = !isTerminalStop && (("CONFIRMED".equals(orderStatus) && !hasDelivery)
                    || (hasDelivery && "PENDING_ASSIGNMENT".equals(deliveryStatus)));
            StepState state = confirmedCurrent
                    ? StepState.CURRENT
                    : (confirmedReached ? StepState.COMPLETED : StepState.UPCOMING);
            steps.add(new TimelineRenderer.Step(
                    "Confirmed & Queued for Dispatch",
                    hasDelivery ? "Delivery record created" : "Awaiting dispatcher confirmation",
                    hasDelivery ? d.createdAt : null,
                    state
            ));
        }

        // 3. Agent Assigned
        if (!isTerminalStop || assignedReached) {
            boolean assignedCurrent = !isTerminalStop && "ASSIGNED".equals(deliveryStatus);
            StepState state = assignedCurrent
                    ? StepState.CURRENT
                    : (assignedReached ? StepState.COMPLETED : StepState.UPCOMING);
            steps.add(new TimelineRenderer.Step(
                    "Courier Assigned",
                    assignedReached && d.assignedAgentName != null
                            ? "Courier: " + d.assignedAgentName
                            : "Pending courier assignment",
                    assignedReached ? d.assignedAt : null,
                    state
            ));
        }

        // 4. Picked Up
        if (!isTerminalStop || pickedUpReached) {
            boolean pickedCurrent = !isTerminalStop && "PICKED_UP".equals(deliveryStatus);
            StepState state = pickedCurrent
                    ? StepState.CURRENT
                    : (pickedUpReached ? StepState.COMPLETED : StepState.UPCOMING);
            steps.add(new TimelineRenderer.Step(
                    "Picked Up",
                    pickedUpReached ? "Package collected from pickup point" : "Waiting for courier pickup",
                    pickedUpReached ? d.pickedUpAt : null,
                    state
            ));
        }

        // 5. In Transit
        if (!isTerminalStop || inTransitReached) {
            boolean transitCurrent = !isTerminalStop && "IN_TRANSIT".equals(deliveryStatus);
            StepState state = transitCurrent
                    ? StepState.CURRENT
                    : (inTransitReached ? StepState.COMPLETED : StepState.UPCOMING);
            steps.add(new TimelineRenderer.Step(
                    "In Transit",
                    inTransitReached ? "Out for delivery to recipient" : "Not yet in transit",
                    inTransitReached ? d.inTransitAt : null,
                    state
            ));
        }

        // 6. Terminal / Final Outcome
        if (isCancelled) {
            steps.add(new TimelineRenderer.Step(
                    "Order Cancelled",
                    o.notes != null && !o.notes.isEmpty() ? o.notes : "Cancelled before delivery",
                    o.updatedAt,
                    StepState.TERMINAL_ERROR
            ));
        } else if (isFailed) {
            steps.add(new TimelineRenderer.Step(
                    "Delivery Attempt Failed",
                    d.failureReason != null && !d.failureReason.isEmpty()
                            ? d.failureReason
                            : "Reported by agent",
                    d.completedAt != null ? d.completedAt : d.updatedAt,
                    StepState.TERMINAL_ERROR
            ));
        } else {
            String proof = hasDelivery && d.proofOfDelivery != null ? "Proof: " + d.proofOfDelivery : "Completed";
            steps.add(new TimelineRenderer.Step(
                    "Delivered",
                    isDelivered ? proof : "Awaiting recipient handoff",
                    isDelivered ? (hasDelivery && d.completedAt != null ? d.completedAt : o.updatedAt) : null,
                    isDelivered ? StepState.CURRENT : StepState.UPCOMING
            ));
        }

        return steps;
    }

    private void bindActions(OrderDto o) {
        String role = tokenManager.getRole();
        boolean isDispatcherOrAdmin = "DISPATCHER".equals(role) || "ADMIN".equals(role);
        boolean isCustomerOrStaff = "CUSTOMER".equals(role) || isDispatcherOrAdmin;

        if (isDispatcherOrAdmin && "CREATED".equals(o.status) && o.delivery == null) {
            dispatchAssignBtn.setVisibility(View.VISIBLE);
            dispatchAssignBtn.setOnClickListener(v -> createDeliveryAndAssign(o));
        } else {
            dispatchAssignBtn.setVisibility(View.GONE);
        }

        if (o.delivery != null && isDispatcherOrAdmin) {
            openDeliveryBtn.setVisibility(View.VISIBLE);
            openDeliveryBtn.setOnClickListener(v -> {
                Intent intent = new Intent(this, DeliveryDetailActivity.class);
                intent.putExtra(DeliveryDetailActivity.EXTRA_DELIVERY_ID, o.delivery.id);
                childLauncher.launch(intent);
            });
        } else {
            openDeliveryBtn.setVisibility(View.GONE);
        }

        boolean canEdit = isCustomerOrStaff && ("CREATED".equals(o.status) || "CONFIRMED".equals(o.status));
        editBtn.setVisibility(canEdit ? View.VISIBLE : View.GONE);
        if (canEdit) {
            editBtn.setOnClickListener(v -> {
                Intent intent = new Intent(this, CreateOrderActivity.class);
                intent.putExtra(CreateOrderActivity.EXTRA_ORDER_ID, o.id);
                intent.putExtra(CreateOrderActivity.EXTRA_PICKUP, o.pickupAddress);
                intent.putExtra(CreateOrderActivity.EXTRA_DELIVERY, o.deliveryAddress);
                intent.putExtra(CreateOrderActivity.EXTRA_RECIPIENT_NAME, o.recipientName);
                intent.putExtra(CreateOrderActivity.EXTRA_RECIPIENT_PHONE, o.recipientPhone);
                intent.putExtra(CreateOrderActivity.EXTRA_PACKAGE_DESC, o.packageDescription);
                intent.putExtra(CreateOrderActivity.EXTRA_WEIGHT, o.weightKg != null ? o.weightKg.toPlainString() : "1.0");
                intent.putExtra(CreateOrderActivity.EXTRA_NOTES, o.notes);
                childLauncher.launch(intent);
            });
        }

        boolean canCancel = isCustomerOrStaff && !"DELIVERED".equals(o.status) && !"CANCELLED".equals(o.status);
        cancelBtn.setVisibility(canCancel ? View.VISIBLE : View.GONE);
        if (canCancel) {
            cancelBtn.setOnClickListener(v -> showCancelDialog(o.id));
        }
    }

    private void createDeliveryAndAssign(OrderDto order) {
        if (isActionInFlight) {
            return;
        }
        isActionInFlight = true;
        dispatchAssignBtn.setEnabled(false);
        AgentPickerDialog.show(
                this,
                apiService,
                callTracker,
                "Select Delivery Agent",
                () -> {
                    isActionInFlight = false;
                    dispatchAssignBtn.setEnabled(true);
                    redirectUnauthorized();
                },
                agent -> callTracker.enqueue(apiService.createDelivery(new CreateDeliveryRequest(order.id)), new CallTracker.ResultHandler<>() {
                    @Override
                    public void onResult(Response<DeliveryDto> createResp) {
                        if (createResp.code() == 401) {
                            isActionInFlight = false;
                            redirectUnauthorized();
                            return;
                        }
                        if (!createResp.isSuccessful() || createResp.body() == null) {
                            isActionInFlight = false;
                            dispatchAssignBtn.setEnabled(true);
                            Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromResponse(createResp), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String deliveryId = createResp.body().id;
                        callTracker.enqueue(apiService.assignDelivery(deliveryId, new AssignDeliveryRequest(agent.id)), new CallTracker.ResultHandler<>() {
                            @Override
                            public void onResult(Response<DeliveryDto> assignResp) {
                                isActionInFlight = false;
                                dispatchAssignBtn.setEnabled(true);
                                if (assignResp.isSuccessful()) {
                                    Toast.makeText(OrderDetailActivity.this, "Assigned to " + agent.fullName, Toast.LENGTH_SHORT).show();
                                    setResult(RESULT_OK);
                                    loadOrder();
                                } else {
                                    Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromResponse(assignResp), Toast.LENGTH_SHORT).show();
                                    loadOrder();
                                }
                            }

                            @Override
                            public void onFailure(Throwable t) {
                                isActionInFlight = false;
                                dispatchAssignBtn.setEnabled(true);
                                Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                            }
                        });
                    }

                    @Override
                    public void onFailure(Throwable t) {
                        isActionInFlight = false;
                        dispatchAssignBtn.setEnabled(true);
                        Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                    }
                }),
                () -> {
                    isActionInFlight = false;
                    dispatchAssignBtn.setEnabled(true);
                }
        );
    }

    private void showCancelDialog(String id) {
        if (isActionInFlight) {
            return;
        }
        TextInputLayout layout = new TextInputLayout(this);
        layout.setHint("Cancellation reason (optional)");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);
        TextInputEditText input = new TextInputEditText(this);
        layout.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Cancel Order")
                .setMessage("Are you sure you want to cancel this order?")
                .setView(layout)
                .setPositiveButton("Cancel Order", (d, w) -> {
                    if (isActionInFlight) {
                        return;
                    }
                    String reason = input.getText() != null ? input.getText().toString().trim() : "";
                    isActionInFlight = true;
                    cancelBtn.setEnabled(false);
                    callTracker.enqueue(
                            apiService.cancelOrder(id, new CancelOrderRequest(reason.isEmpty() ? null : reason)),
                            new CallTracker.ResultHandler<>() {
                                @Override
                                public void onResult(Response<OrderDto> response) {
                                    isActionInFlight = false;
                                    cancelBtn.setEnabled(true);
                                    if (response.code() == 401) {
                                        redirectUnauthorized();
                                        return;
                                    }
                                    if (response.isSuccessful() && response.body() != null) {
                                        currentOrder = response.body();
                                        bindOrder(currentOrder);
                                        setResult(RESULT_OK);
                                        Toast.makeText(OrderDetailActivity.this, "Order cancelled", Toast.LENGTH_SHORT).show();
                                    } else {
                                        Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                                    }
                                }

                                @Override
                                public void onFailure(Throwable t) {
                                    isActionInFlight = false;
                                    cancelBtn.setEnabled(true);
                                    Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                                }
                            }
                    );
                })
                .setNegativeButton("Keep Order", null)
                .show();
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
