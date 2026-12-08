package com.example.secureroute.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.secureroute.MainActivity;
import com.example.secureroute.R;
import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.model.AuthModels.AuthResponse;
import com.example.secureroute.data.model.AuthModels.LoginRequest;
import com.example.secureroute.data.model.AuthModels.RegisterRequest;
import com.example.secureroute.data.remote.ApiClient;
import com.example.secureroute.data.remote.ApiService;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {

    private TokenManager tokenManager;
    private ApiService apiService;
    private boolean registerMode = false;

    private TextInputLayout fullNameLayout;
    private TextInputEditText fullNameInput;
    private TextInputEditText emailInput;
    private TextInputEditText passwordInput;
    private TextView errorText;
    private Button submitButton;
    private Button toggleModeButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        tokenManager = new TokenManager(this);
        if (tokenManager.isLoggedIn()) {
            navigateToMain();
            return;
        }
        apiService = ApiClient.create(tokenManager);

        setContentView(R.layout.activity_login);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.login_root), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        fullNameLayout = findViewById(R.id.full_name_layout);
        fullNameInput = findViewById(R.id.full_name_input);
        emailInput = findViewById(R.id.email_input);
        passwordInput = findViewById(R.id.password_input);
        errorText = findViewById(R.id.error_text);
        submitButton = findViewById(R.id.submit_button);
        toggleModeButton = findViewById(R.id.toggle_mode_button);

        toggleModeButton.setOnClickListener(v -> {
            registerMode = !registerMode;
            fullNameLayout.setVisibility(registerMode ? View.VISIBLE : View.GONE);
            submitButton.setText(registerMode ? R.string.register : R.string.sign_in);
            toggleModeButton.setText(registerMode ? R.string.sign_in : R.string.register);
            errorText.setVisibility(View.GONE);
        });

        submitButton.setOnClickListener(v -> submit());
    }

    private void submit() {
        String email = textOf(emailInput);
        String password = textOf(passwordInput);
        if (email.isEmpty() || password.isEmpty()) {
            showError("Email and password are required");
            return;
        }
        errorText.setVisibility(View.GONE);
        submitButton.setEnabled(false);

        Call<AuthResponse> call;
        if (registerMode) {
            String fullName = textOf(fullNameInput);
            if (fullName.isEmpty()) {
                submitButton.setEnabled(true);
                showError("Full name is required");
                return;
            }
            call = apiService.register(new RegisterRequest(email, fullName, password));
        } else {
            call = apiService.login(new LoginRequest(email, password));
        }

        call.enqueue(new Callback<AuthResponse>() {
            @Override
            public void onResponse(Call<AuthResponse> call, Response<AuthResponse> response) {
                submitButton.setEnabled(true);
                if (response.isSuccessful() && response.body() != null && response.body().user != null) {
                    AuthResponse body = response.body();
                    tokenManager.saveSession(
                            body.token,
                            body.user.id,
                            body.user.email,
                            body.user.fullName,
                            body.user.role
                    );
                    navigateToMain();
                } else {
                    showError("Authentication failed (" + response.code() + ")");
                }
            }

            @Override
            public void onFailure(Call<AuthResponse> call, Throwable t) {
                submitButton.setEnabled(true);
                showError("Network error: " + t.getMessage());
            }
        });
    }

    private void showError(String message) {
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
    }

    private String textOf(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private void navigateToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
