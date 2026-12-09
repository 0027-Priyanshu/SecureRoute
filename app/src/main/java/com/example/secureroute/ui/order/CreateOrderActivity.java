package com.example.secureroute.ui.order;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.secureroute.R;
import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.model.OrderModels.CreateOrderRequest;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.model.OrderModels.UpdateOrderRequest;
import com.example.secureroute.data.remote.ApiClient;
import com.example.secureroute.data.remote.ApiService;
import com.example.secureroute.ui.LoginActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.math.BigDecimal;

import retrofit2.Response;

public class CreateOrderActivity extends AppCompatActivity {

    public static final String EXTRA_ORDER_ID = "extra_order_id";
    public static final String EXTRA_PICKUP = "extra_pickup";
    public static final String EXTRA_DELIVERY = "extra_delivery";
    public static final String EXTRA_RECIPIENT_NAME = "extra_recipient_name";
    public static final String EXTRA_RECIPIENT_PHONE = "extra_recipient_phone";
    public static final String EXTRA_PACKAGE_DESC = "extra_package_desc";
    public static final String EXTRA_WEIGHT = "extra_weight";
    public static final String EXTRA_NOTES = "extra_notes";

    private TokenManager tokenManager;
    private ApiService apiService;
    private final CallTracker callTracker = new CallTracker();

    private String editingOrderId;
    private TextInputLayout pickupLayout;
    private TextInputLayout deliveryLayout;
    private TextInputLayout recipientNameLayout;
    private TextInputLayout recipientPhoneLayout;
    private TextInputLayout packageDescLayout;
    private TextInputLayout weightLayout;
    private TextInputEditText pickupInput;
    private TextInputEditText deliveryInput;
    private TextInputEditText recipientNameInput;
    private TextInputEditText recipientPhoneInput;
    private TextInputEditText packageDescInput;
    private TextInputEditText weightInput;
    private TextInputEditText notesInput;
    private TextView errorView;
    private LinearProgressIndicator progress;
    private MaterialButton submitButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_create_order);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.create_order_root), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        tokenManager = new TokenManager(this);
        apiService = ApiClient.create(tokenManager);

        ImageButton back = findViewById(R.id.create_order_back);
        TextView titleView = findViewById(R.id.create_order_title);
        pickupLayout = findViewById(R.id.pickup_layout);
        deliveryLayout = findViewById(R.id.delivery_layout);
        recipientNameLayout = findViewById(R.id.recipient_name_layout);
        recipientPhoneLayout = findViewById(R.id.recipient_phone_layout);
        packageDescLayout = findViewById(R.id.package_desc_layout);
        weightLayout = findViewById(R.id.weight_layout);

        pickupInput = findViewById(R.id.pickup_input);
        deliveryInput = findViewById(R.id.delivery_input);
        recipientNameInput = findViewById(R.id.recipient_name_input);
        recipientPhoneInput = findViewById(R.id.recipient_phone_input);
        packageDescInput = findViewById(R.id.package_desc_input);
        weightInput = findViewById(R.id.weight_input);
        notesInput = findViewById(R.id.notes_input);
        errorView = findViewById(R.id.create_order_error);
        progress = findViewById(R.id.create_order_progress);
        submitButton = findViewById(R.id.create_order_submit);

        editingOrderId = getIntent().getStringExtra(EXTRA_ORDER_ID);
        if (editingOrderId != null) {
            titleView.setText(R.string.edit_order);
            submitButton.setText("Save Order Changes");
            pickupInput.setText(getIntent().getStringExtra(EXTRA_PICKUP));
            deliveryInput.setText(getIntent().getStringExtra(EXTRA_DELIVERY));
            recipientNameInput.setText(getIntent().getStringExtra(EXTRA_RECIPIENT_NAME));
            recipientPhoneInput.setText(getIntent().getStringExtra(EXTRA_RECIPIENT_PHONE));
            packageDescInput.setText(getIntent().getStringExtra(EXTRA_PACKAGE_DESC));
            weightInput.setText(getIntent().getStringExtra(EXTRA_WEIGHT));
            notesInput.setText(getIntent().getStringExtra(EXTRA_NOTES));
        }

        back.setOnClickListener(v -> finish());
        submitButton.setOnClickListener(v -> submitOrder());
    }

    private void submitOrder() {
        clearErrors();
        String pickup = textOf(pickupInput);
        String delivery = textOf(deliveryInput);
        String recipientName = textOf(recipientNameInput);
        String recipientPhone = textOf(recipientPhoneInput);
        String packageDesc = textOf(packageDescInput);
        String weightStr = textOf(weightInput);
        String notes = textOf(notesInput);

        boolean valid = true;
        if (pickup.isEmpty()) {
            pickupLayout.setError("Pickup address is required");
            valid = false;
        }
        if (delivery.isEmpty()) {
            deliveryLayout.setError("Delivery address is required");
            valid = false;
        }
        if (recipientName.isEmpty()) {
            recipientNameLayout.setError("Recipient name is required");
            valid = false;
        }
        if (recipientPhone.isEmpty()) {
            recipientPhoneLayout.setError("Recipient phone is required");
            valid = false;
        }
        if (packageDesc.isEmpty()) {
            packageDescLayout.setError("Package description is required");
            valid = false;
        }
        BigDecimal weight = null;
        try {
            weight = new BigDecimal(weightStr);
            if (weight.compareTo(new BigDecimal("0.1")) < 0 || weight.compareTo(new BigDecimal("5000.0")) > 0) {
                weightLayout.setError("Weight must be between 0.1 and 5000.0 kg");
                valid = false;
            }
        } catch (Exception e) {
            weightLayout.setError("Enter a valid numeric weight");
            valid = false;
        }
        if (!valid) {
            return;
        }

        setLoading(true);
        CallTracker.ResultHandler<OrderDto> handler = new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<OrderDto> response) {
                setLoading(false);
                if (response.isSuccessful() && response.body() != null) {
                    Toast.makeText(
                            CreateOrderActivity.this,
                            editingOrderId == null ? "Order created" : "Order updated",
                            Toast.LENGTH_SHORT
                    ).show();
                    setResult(RESULT_OK);
                    finish();
                } else if (response.code() == 401) {
                    tokenManager.clear();
                    Intent intent = new Intent(CreateOrderActivity.this, LoginActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                } else {
                    showError(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Throwable t) {
                setLoading(false);
                showError(ApiErrorParser.fromThrowable(t));
            }
        };

        String cleanNotes = notes.isEmpty() ? null : notes;
        if (editingOrderId != null) {
            callTracker.enqueue(apiService.updateOrder(
                    editingOrderId,
                    new UpdateOrderRequest(pickup, delivery, recipientName, recipientPhone, packageDesc, weight, cleanNotes)
            ), handler);
        } else {
            callTracker.enqueue(apiService.createOrder(
                    new CreateOrderRequest(pickup, delivery, recipientName, recipientPhone, packageDesc, weight, cleanNotes)
            ), handler);
        }
    }

    private void clearErrors() {
        pickupLayout.setError(null);
        deliveryLayout.setError(null);
        recipientNameLayout.setError(null);
        recipientPhoneLayout.setError(null);
        packageDescLayout.setError(null);
        weightLayout.setError(null);
        errorView.setVisibility(View.GONE);
    }

    private void setLoading(boolean loading) {
        submitButton.setEnabled(!loading);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void showError(String message) {
        errorView.setText(message);
        errorView.setVisibility(View.VISIBLE);
    }

    private static String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        callTracker.dispose();
    }
}
