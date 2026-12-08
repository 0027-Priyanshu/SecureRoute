package com.example.secureroute;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.model.AuthModels.UserDto;
import com.example.secureroute.data.model.DeliveryModels.*;
import com.example.secureroute.data.model.OrderModels.*;
import com.example.secureroute.data.remote.ApiClient;
import com.example.secureroute.data.remote.ApiService;
import com.example.secureroute.ui.LoginActivity;
import com.example.secureroute.ui.LogisticsItemAdapter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    private TokenManager tokenManager;
    private ApiService apiService;
    private LogisticsItemAdapter adapter;
    private SwipeRefreshLayout swipeRefresh;
    private TextView statusBanner;
    private Button primaryActionButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        tokenManager = new TokenManager(this);
        if (!tokenManager.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        apiService = ApiClient.create(tokenManager);

        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        TextView userBadge = findViewById(R.id.user_badge);
        String role = tokenManager.getRole() != null ? tokenManager.getRole() : "CUSTOMER";
        userBadge.setText(tokenManager.getFullName() + " • " + role);

        statusBanner = findViewById(R.id.status_banner);
        primaryActionButton = findViewById(R.id.primary_action_button);
        Button refreshButton = findViewById(R.id.refresh_button);
        Button logoutButton = findViewById(R.id.logout_button);
        swipeRefresh = findViewById(R.id.swipe_refresh);

        RecyclerView recyclerView = findViewById(R.id.items_recycler);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new LogisticsItemAdapter();
        recyclerView.setAdapter(adapter);

        configureRoleActions(role);

        refreshButton.setOnClickListener(v -> loadRoleDashboard(role));
        swipeRefresh.setOnRefreshListener(() -> loadRoleDashboard(role));
        logoutButton.setOnClickListener(v -> performLogout());

        loadRoleDashboard(role);
    }

    private void performLogout() {
        apiService.logout().enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                finishLogout();
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                finishLogout();
            }
        });
    }

    private void finishLogout() {
        tokenManager.clear();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    private void configureRoleActions(String role) {
        if ("CUSTOMER".equals(role)) {
            primaryActionButton.setVisibility(View.VISIBLE);
            primaryActionButton.setText("New Order");
            primaryActionButton.setOnClickListener(v -> showCreateOrderDialog());
        } else if ("DISPATCHER".equals(role)) {
            primaryActionButton.setVisibility(View.VISIBLE);
            primaryActionButton.setText("Create Delivery");
            primaryActionButton.setOnClickListener(v -> showCreateDeliveryDialog());
        } else {
            primaryActionButton.setVisibility(View.GONE);
        }
    }

    private void loadRoleDashboard(String role) {
        swipeRefresh.setRefreshing(true);
        if ("CUSTOMER".equals(role)) {
            statusBanner.setText("Customer Orders");
            apiService.listOrders().enqueue(new Callback<List<OrderDto>>() {
                @Override
                public void onResponse(Call<List<OrderDto>> call, Response<List<OrderDto>> response) {
                    swipeRefresh.setRefreshing(false);
                    if (response.isSuccessful() && response.body() != null) {
                        List<LogisticsItemAdapter.CardItem> cards = new ArrayList<>();
                        for (OrderDto o : response.body()) {
                            String actionLabel = ("CREATED".equals(o.status) || "CONFIRMED".equals(o.status)) ? "Cancel Order" : null;
                            cards.add(new LogisticsItemAdapter.CardItem(
                                    o.id,
                                    o.trackingCode + " • " + o.status,
                                    o.packageDescription + "\nTo: " + o.deliveryAddress + " (" + o.recipientName + ")",
                                    actionLabel,
                                    actionLabel == null ? null : () -> cancelOrder(o.id)
                            ));
                        }
                        adapter.submitList(cards);
                    } else if (response.code() == 401) {
                        finishLogout();
                    } else {
                        showToast("Failed to load orders: " + response.code());
                    }
                }

                @Override
                public void onFailure(Call<List<OrderDto>> call, Throwable t) {
                    swipeRefresh.setRefreshing(false);
                    showToast("Network error: " + t.getMessage());
                }
            });
        } else if ("ADMIN".equals(role)) {
            statusBanner.setText("Admin — Users");
            apiService.listUsers().enqueue(new Callback<List<UserDto>>() {
                @Override
                public void onResponse(Call<List<UserDto>> call, Response<List<UserDto>> response) {
                    swipeRefresh.setRefreshing(false);
                    if (response.isSuccessful() && response.body() != null) {
                        List<LogisticsItemAdapter.CardItem> cards = new ArrayList<>();
                        for (UserDto u : response.body()) {
                            cards.add(new LogisticsItemAdapter.CardItem(
                                    u.id,
                                    u.fullName + " • " + u.role,
                                    u.email + " • Active: " + u.active,
                                    null,
                                    null
                            ));
                        }
                        adapter.submitList(cards);
                    } else {
                        handleHttpError(response.code(), "Failed to load users: ");
                    }
                }

                @Override
                public void onFailure(Call<List<UserDto>> call, Throwable t) {
                    swipeRefresh.setRefreshing(false);
                    showToast("Network error: " + t.getMessage());
                }
            });
        } else {
            statusBanner.setText("DISPATCHER".equals(role) ? "Dispatch Queue" : "Assigned Deliveries");
            apiService.listDeliveries().enqueue(new Callback<List<DeliveryDto>>() {
                @Override
                public void onResponse(Call<List<DeliveryDto>> call, Response<List<DeliveryDto>> response) {
                    swipeRefresh.setRefreshing(false);
                    if (response.isSuccessful() && response.body() != null) {
                        List<LogisticsItemAdapter.CardItem> cards = new ArrayList<>();
                        for (DeliveryDto d : response.body()) {
                            String subtitle = "To: " + d.deliveryAddress
                                    + "\nRecipient: " + d.recipientName
                                    + (d.assignedAgentName != null ? "\nAgent: " + d.assignedAgentName : "");
                            String actionLabel = "DELIVERY_AGENT".equals(role) && "ASSIGNED".equals(d.status)
                                    ? "Mark In Transit"
                                    : ("DELIVERY_AGENT".equals(role) && "IN_TRANSIT".equals(d.status) ? "Complete" : null);
                            Runnable action = null;
                            if ("Mark In Transit".equals(actionLabel)) {
                                action = () -> markInTransit(d.id);
                            } else if ("Complete".equals(actionLabel)) {
                                action = () -> completeDelivery(d.id);
                            }
                            cards.add(new LogisticsItemAdapter.CardItem(
                                    d.id,
                                    d.trackingCode + " • " + d.status,
                                    subtitle,
                                    actionLabel,
                                    action
                            ));
                        }
                        adapter.submitList(cards);
                    } else {
                        handleHttpError(response.code(), "Failed to load deliveries: ");
                    }
                }

                @Override
                public void onFailure(Call<List<DeliveryDto>> call, Throwable t) {
                    swipeRefresh.setRefreshing(false);
                    showToast("Network error: " + t.getMessage());
                }
            });
        }
    }

    private void showCreateOrderDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 24, 48, 8);

        EditText pickup = new EditText(this);
        pickup.setHint("Pickup address");
        EditText delivery = new EditText(this);
        delivery.setHint("Delivery address");
        EditText recipient = new EditText(this);
        recipient.setHint("Recipient name");
        EditText phone = new EditText(this);
        phone.setHint("Recipient phone");
        EditText desc = new EditText(this);
        desc.setHint("Package description");
        EditText weight = new EditText(this);
        weight.setHint("Weight (kg)");
        weight.setText("1.5");

        container.addView(pickup);
        container.addView(delivery);
        container.addView(recipient);
        container.addView(phone);
        container.addView(desc);
        container.addView(weight);

        new AlertDialog.Builder(this)
                .setTitle("Create Delivery Order")
                .setView(container)
                .setPositiveButton("Submit", (dialog, which) -> {
                    BigDecimal w;
                    try {
                        w = new BigDecimal(weight.getText().toString().trim());
                    } catch (Exception e) {
                        w = BigDecimal.ONE;
                    }
                    CreateOrderRequest req = new CreateOrderRequest(
                            pickup.getText().toString().trim(),
                            delivery.getText().toString().trim(),
                            recipient.getText().toString().trim(),
                            phone.getText().toString().trim(),
                            desc.getText().toString().trim(),
                            w,
                            null
                    );
                    apiService.createOrder(req).enqueue(new Callback<OrderDto>() {
                        @Override
                        public void onResponse(Call<OrderDto> call, Response<OrderDto> response) {
                            if (response.isSuccessful()) {
                                showToast("Order created");
                                loadRoleDashboard("CUSTOMER");
                            } else {
                                handleHttpError(response.code(), "Create failed: ");
                            }
                        }

                        @Override
                        public void onFailure(Call<OrderDto> call, Throwable t) {
                            showToast("Error: " + t.getMessage());
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCreateDeliveryDialog() {
        EditText orderIdInput = new EditText(this);
        orderIdInput.setHint("Order UUID");
        new AlertDialog.Builder(this)
                .setTitle("Create Delivery for Order")
                .setView(orderIdInput)
                .setPositiveButton("Create", (d, w) -> apiService.createDelivery(
                        new CreateDeliveryRequest(orderIdInput.getText().toString().trim())
                ).enqueue(new Callback<DeliveryDto>() {
                    @Override
                    public void onResponse(Call<DeliveryDto> call, Response<DeliveryDto> response) {
                        if (response.isSuccessful()) {
                            showToast("Delivery created");
                            loadRoleDashboard("DISPATCHER");
                        } else {
                            handleHttpError(response.code(), "Failed: ");
                        }
                    }

                    @Override
                    public void onFailure(Call<DeliveryDto> call, Throwable t) {
                        showToast("Error: " + t.getMessage());
                    }
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void cancelOrder(String orderId) {
        apiService.cancelOrder(orderId, new CancelOrderRequest("Cancelled by user"))
                .enqueue(new Callback<OrderDto>() {
                    @Override
                    public void onResponse(Call<OrderDto> call, Response<OrderDto> response) {
                        if (response.isSuccessful()) {
                            showToast("Order cancelled");
                            loadRoleDashboard(tokenManager.getRole());
                        } else {
                            handleHttpError(response.code(), "Cancel failed: ");
                        }
                    }

                    @Override
                    public void onFailure(Call<OrderDto> call, Throwable t) {
                        showToast("Error: " + t.getMessage());
                    }
                });
    }

    private void markInTransit(String deliveryId) {
        apiService.updateDeliveryStatus(deliveryId, new UpdateDeliveryStatusRequest("IN_TRANSIT"))
                .enqueue(new Callback<DeliveryDto>() {
                    @Override
                    public void onResponse(Call<DeliveryDto> call, Response<DeliveryDto> response) {
                        if (response.isSuccessful()) {
                            showToast("Marked IN_TRANSIT");
                            loadRoleDashboard(tokenManager.getRole());
                        } else {
                            handleHttpError(response.code(), "Update failed: ");
                        }
                    }

                    @Override
                    public void onFailure(Call<DeliveryDto> call, Throwable t) {
                        showToast("Error: " + t.getMessage());
                    }
                });
    }

    private void completeDelivery(String deliveryId) {
        apiService.completeDelivery(deliveryId, new CompleteDeliveryRequest("Delivered to recipient"))
                .enqueue(new Callback<DeliveryDto>() {
                    @Override
                    public void onResponse(Call<DeliveryDto> call, Response<DeliveryDto> response) {
                        if (response.isSuccessful()) {
                            showToast("Delivery completed");
                            loadRoleDashboard(tokenManager.getRole());
                        } else {
                            handleHttpError(response.code(), "Complete failed: ");
                        }
                    }

                    @Override
                    public void onFailure(Call<DeliveryDto> call, Throwable t) {
                        showToast("Error: " + t.getMessage());
                    }
                });
    }

    private void handleHttpError(int statusCode, String prefix) {
        if (isSessionExpiredStatus(statusCode)) {
            finishLogout();
        } else {
            showToast(prefix + statusCode);
        }
    }

    public static boolean isSessionExpiredStatus(int statusCode) {
        return statusCode == 401;
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
