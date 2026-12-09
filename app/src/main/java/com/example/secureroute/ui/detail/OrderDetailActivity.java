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
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.ui.order.CreateOrderActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.button.MaterialButton;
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
    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private View contentGroup;
    private TextView statusPill;
    private TextView trackingView;
    private TextView packageView;
    private TextView notesView;
    private TextView customerView;
    private TextView routeView;
    private TextView recipientView;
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
        trackingView = findViewById(R.id.order_detail_tracking);
        packageView = findViewById(R.id.order_detail_package);
        notesView = findViewById(R.id.order_detail_notes);
        customerView = findViewById(R.id.order_detail_customer);
        routeView = findViewById(R.id.order_detail_route);
        recipientView = findViewById(R.id.order_detail_recipient);
        timelineContainer = findViewById(R.id.order_timeline_container);
        dispatchAssignBtn = findViewById(R.id.btn_order_dispatch_assign);
        openDeliveryBtn = findViewById(R.id.btn_order_open_delivery);
        editBtn = findViewById(R.id.btn_order_edit);
        cancelBtn = findViewById(R.id.btn_order_cancel);

        back.setOnClickListener(v -> finish());
        swipeRefresh.setOnRefreshListener(this::loadOrder);
        loadOrder();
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

        renderTimeline(o);
        bindActions(o);
    }

    private void renderTimeline(OrderDto o) {
        List<TimelineRenderer.Step> steps = new ArrayList<>();
        DeliverySummaryDto d = o.delivery;

        steps.add(new TimelineRenderer.Step(
                "Order Created",
                "Submitted by " + o.customerEmail,
                o.createdAt,
                true,
                false
        ));

        boolean hasDelivery = d != null;
        steps.add(new TimelineRenderer.Step(
                "Confirmed & Queued for Dispatch",
                hasDelivery ? "Delivery record created" : "Awaiting dispatcher confirmation",
                hasDelivery ? d.createdAt : null,
                hasDelivery || "CONFIRMED".equals(o.status) || "IN_DELIVERY".equals(o.status) || "DELIVERED".equals(o.status),
                false
        ));

        boolean assigned = hasDelivery && d.assignedAt != null;
        steps.add(new TimelineRenderer.Step(
                "Agent Assigned",
                assigned && d.assignedAgentName != null ? "Courier: " + d.assignedAgentName : "Pending courier assignment",
                assigned ? d.assignedAt : null,
                assigned,
                false
        ));

        boolean pickedUp = hasDelivery && d.pickedUpAt != null;
        steps.add(new TimelineRenderer.Step(
                "Picked Up",
                pickedUp ? "Package collected from pickup hub" : "Waiting for courier pickup",
                pickedUp ? d.pickedUpAt : null,
                pickedUp,
                false
        ));

        boolean inTransit = hasDelivery && d.inTransitAt != null;
        steps.add(new TimelineRenderer.Step(
                "In Transit",
                inTransit ? "Out for delivery to recipient" : "Not yet in transit",
                inTransit ? d.inTransitAt : null,
                inTransit,
                false
        ));

        if ("CANCELLED".equals(o.status) || (hasDelivery && "CANCELLED".equals(d.status))) {
            steps.add(new TimelineRenderer.Step(
                    "Order Cancelled",
                    o.notes != null && !o.notes.isEmpty() ? o.notes : "Cancelled before delivery",
                    o.updatedAt,
                    true,
                    true
            ));
        } else if (hasDelivery && "FAILED".equals(d.status)) {
            steps.add(new TimelineRenderer.Step(
                    "Delivery Attempt Failed",
                    d.failureReason != null ? d.failureReason : "Reported by agent",
                    d.completedAt != null ? d.completedAt : d.updatedAt,
                    true,
                    true
            ));
        } else {
            boolean delivered = "DELIVERED".equals(o.status) || (hasDelivery && "DELIVERED".equals(d.status));
            String proof = hasDelivery && d.proofOfDelivery != null ? "Proof: " + d.proofOfDelivery : "Pending completion";
            steps.add(new TimelineRenderer.Step(
                    "Delivered",
                    delivered ? proof : "Awaiting recipient handoff",
                    delivered ? (hasDelivery ? d.completedAt : o.updatedAt) : null,
                    delivered,
                    false
            ));
        }

        TimelineRenderer.render(timelineContainer, steps);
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

        if (o.delivery != null && (isDispatcherOrAdmin || "ADMIN".equals(role))) {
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
        AgentPickerDialog.show(
                this,
                apiService,
                callTracker,
                "Select Delivery Agent",
                this::redirectUnauthorized,
                agent -> {
                    dispatchAssignBtn.setEnabled(false);
                    callTracker.enqueue(apiService.createDelivery(new CreateDeliveryRequest(order.id)), new CallTracker.ResultHandler<>() {
                        @Override
                        public void onResult(Response<DeliveryDto> createResp) {
                            if (createResp.code() == 401) {
                                redirectUnauthorized();
                                return;
                            }
                            if (!createResp.isSuccessful() || createResp.body() == null) {
                                dispatchAssignBtn.setEnabled(true);
                                Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromResponse(createResp), Toast.LENGTH_SHORT).show();
                                return;
                            }
                            String deliveryId = createResp.body().id;
                            callTracker.enqueue(apiService.assignDelivery(deliveryId, new AssignDeliveryRequest(agent.id)), new CallTracker.ResultHandler<>() {
                                @Override
                                public void onResult(Response<DeliveryDto> assignResp) {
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
                                    dispatchAssignBtn.setEnabled(true);
                                    Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                                }
                            });
                        }

                        @Override
                        public void onFailure(Throwable t) {
                            dispatchAssignBtn.setEnabled(true);
                            Toast.makeText(OrderDetailActivity.this, ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
        );
    }

    private void showCancelDialog(String id) {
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
                    String reason = input.getText() != null ? input.getText().toString().trim() : "";
                    cancelBtn.setEnabled(false);
                    callTracker.enqueue(
                            apiService.cancelOrder(id, new CancelOrderRequest(reason.isEmpty() ? null : reason)),
                            new CallTracker.ResultHandler<>() {
                                @Override
                                public void onResult(Response<OrderDto> response) {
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
