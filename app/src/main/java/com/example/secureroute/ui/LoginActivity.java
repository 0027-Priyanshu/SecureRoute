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
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.regex.Pattern;

import retrofit2.Call;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {

    private static final Pattern PASSWORD_POLICY = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{10,100}$"
    );

    private TokenManager tokenManager;
    private ApiService apiService;
    private final CallTracker callTracker = new CallTracker();
    private boolean registerMode = false;

    private TextView cardTitle;
    private TextInputLayout fullNameLayout;
    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText fullNameInput;
    private TextInputEditText emailInput;
    private TextInputEditText passwordInput;
    private TextView errorText;
    private LinearProgressIndicator progress;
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

        cardTitle = findViewById(R.id.auth_card_title);
        fullNameLayout = findViewById(R.id.full_name_layout);
        emailLayout = findViewById(R.id.email_layout);
        passwordLayout = findViewById(R.id.password_layout);
        fullNameInput = findViewById(R.id.full_name_input);
        emailInput = findViewById(R.id.email_input);
        passwordInput = findViewById(R.id.password_input);
        errorText = findViewById(R.id.error_text);
        progress = findViewById(R.id.auth_progress);
        submitButton = findViewById(R.id.submit_button);
        toggleModeButton = findViewById(R.id.toggle_mode_button);

        toggleModeButton.setOnClickListener(v -> {
            registerMode = !registerMode;
            clearFieldErrors();
            fullNameLayout.setVisibility(registerMode ? View.VISIBLE : View.GONE);
            cardTitle.setText(registerMode ? R.string.register : R.string.sign_in);
            submitButton.setText(registerMode ? R.string.register : R.string.sign_in);
            toggleModeButton.setText(registerMode ? R.string.switch_to_login : R.string.switch_to_register);
            passwordLayout.setHelperText(registerMode ? getString(R.string.password_policy_helper) : null);
            errorText.setVisibility(View.GONE);
        });

        submitButton.setOnClickListener(v -> submit());
    }

    private void submit() {
        clearFieldErrors();
        String email = textOf(emailInput);
        String password = textOf(passwordInput);

        boolean valid = true;
        if (registerMode) {
            String fullName = textOf(fullNameInput);
            if (fullName.length() < 2) {
                fullNameLayout.setError("Enter at least 2 characters");
                valid = false;
            }
        }
        if (email.isEmpty() || !email.contains("@")) {
            emailLayout.setError("Enter a valid email address");
            valid = false;
        }
        if (password.isEmpty()) {
            passwordLayout.setError("Password is required");
            valid = false;
        } else if (registerMode && !PASSWORD_POLICY.matcher(password).matches()) {
            passwordLayout.setError("10+ chars with upper, lower, number, and symbol");
            valid = false;
        }
        if (!valid) {
            return;
        }

        errorText.setVisibility(View.GONE);
        setLoading(true);

        Call<AuthResponse> call = registerMode
                ? apiService.register(new RegisterRequest(email, textOf(fullNameInput), password))
                : apiService.login(new LoginRequest(email, password));

        callTracker.enqueue(call, new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<AuthResponse> response) {
                setLoading(false);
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
                    showError(ApiErrorParser.fromResponse(response));
                }
            }

            @Override
            public void onFailure(Throwable t) {
                setLoading(false);
                showError(ApiErrorParser.fromThrowable(t));
            }
        });
    }

    private void clearFieldErrors() {
        fullNameLayout.setError(null);
        emailLayout.setError(null);
        passwordLayout.setError(null);
    }

    private void setLoading(boolean loading) {
        submitButton.setEnabled(!loading);
        toggleModeButton.setEnabled(!loading);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void showError(String message) {
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
    }

    private static String textOf(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private void navigateToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        callTracker.dispose();
    }
}
