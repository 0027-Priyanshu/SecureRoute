package com.example.secureroute;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.remote.ApiClient;
import com.example.secureroute.data.remote.ApiService;
import com.example.secureroute.ui.LoginActivity;
import com.example.secureroute.ui.admin.AdminAuditFragment;
import com.example.secureroute.ui.admin.AdminDashboardFragment;
import com.example.secureroute.ui.admin.AdminOperationsFragment;
import com.example.secureroute.ui.admin.AdminUsersFragment;
import com.example.secureroute.ui.agent.AgentDashboardFragment;
import com.example.secureroute.ui.agent.AgentDeliveriesFragment;
import com.example.secureroute.ui.common.ProfileFragment;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.customer.CustomerDashboardFragment;
import com.example.secureroute.ui.customer.CustomerOrdersFragment;
import com.example.secureroute.ui.dispatcher.DispatcherDashboardFragment;
import com.example.secureroute.ui.dispatcher.DispatcherDeliveriesFragment;
import com.example.secureroute.ui.dispatcher.DispatcherQueueFragment;
import com.example.secureroute.util.CallTracker;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import retrofit2.Response;

public class MainActivity extends AppCompatActivity implements SessionHost {

    private static final String STATE_SELECTED_TAB = "state_selected_tab";

    private TokenManager tokenManager;
    private ApiService apiService;
    private final CallTracker callTracker = new CallTracker();

    private String role;
    private TextView headerTitle;
    private BottomNavigationView bottomNav;
    private int selectedTabId = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());

        tokenManager = new TokenManager(this);
        if (!tokenManager.isLoggedIn()) {
            redirectToLogin();
            return;
        }
        apiService = ApiClient.create(tokenManager);
        role = tokenManager.getRole() != null ? tokenManager.getRole() : "CUSTOMER";

        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        headerTitle = findViewById(R.id.header_title);
        TextView userBadge = findViewById(R.id.user_badge);
        TextView rolePill = findViewById(R.id.role_pill);
        ImageButton profileButton = findViewById(R.id.header_profile_button);
        ImageButton logoutButton = findViewById(R.id.logout_button);
        bottomNav = findViewById(R.id.bottom_navigation);

        String name = tokenManager.getFullName() != null ? tokenManager.getFullName() : tokenManager.getEmail();
        userBadge.setText(name);
        StatusStyleHelper.applyPill(rolePill, role);

        if ("ADMIN".equals(role)) {
            profileButton.setVisibility(View.VISIBLE);
            profileButton.setOnClickListener(v -> showFragment(new ProfileFragment(), "Profile", 0));
        }

        logoutButton.setOnClickListener(v -> requestLogoutConfirmation());

        configureNavigationMenu();

        if (savedInstanceState != null) {
            selectedTabId = savedInstanceState.getInt(STATE_SELECTED_TAB, defaultTabForRole(role));
        } else {
            selectedTabId = defaultTabForRole(role);
        }

        if (selectedTabId != 0) {
            bottomNav.setSelectedItemId(selectedTabId);
        } else {
            showFragment(new ProfileFragment(), "Profile", 0);
        }
    }

    private void configureNavigationMenu() {
        bottomNav.getMenu().clear();
        switch (role) {
            case "DISPATCHER":
                bottomNav.inflateMenu(R.menu.nav_dispatcher);
                break;
            case "DELIVERY_AGENT":
                bottomNav.inflateMenu(R.menu.nav_agent);
                break;
            case "ADMIN":
                bottomNav.inflateMenu(R.menu.nav_admin);
                break;
            default:
                bottomNav.inflateMenu(R.menu.nav_customer);
                break;
        }

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            selectedTabId = id;
            Fragment target = createFragmentForTab(id);
            String title = item.getTitle() != null ? item.getTitle().toString() : getString(R.string.app_name);
            if (target != null) {
                showFragment(target, title, id);
                return true;
            }
            return false;
        });
    }

    private int defaultTabForRole(String currentRole) {
        switch (currentRole) {
            case "DISPATCHER":
                return R.id.nav_dispatcher_dashboard;
            case "DELIVERY_AGENT":
                return R.id.nav_agent_dashboard;
            case "ADMIN":
                return R.id.nav_admin_dashboard;
            default:
                return R.id.nav_customer_dashboard;
        }
    }

    private Fragment createFragmentForTab(int menuId) {
        if (menuId == R.id.nav_customer_dashboard) {
            return new CustomerDashboardFragment();
        } else if (menuId == R.id.nav_customer_orders) {
            return new CustomerOrdersFragment();
        } else if (menuId == R.id.nav_dispatcher_dashboard) {
            return new DispatcherDashboardFragment();
        } else if (menuId == R.id.nav_dispatcher_queue) {
            return new DispatcherQueueFragment();
        } else if (menuId == R.id.nav_dispatcher_deliveries) {
            return new DispatcherDeliveriesFragment();
        } else if (menuId == R.id.nav_agent_dashboard) {
            return new AgentDashboardFragment();
        } else if (menuId == R.id.nav_agent_deliveries) {
            return new AgentDeliveriesFragment();
        } else if (menuId == R.id.nav_admin_dashboard) {
            return new AdminDashboardFragment();
        } else if (menuId == R.id.nav_admin_users) {
            return new AdminUsersFragment();
        } else if (menuId == R.id.nav_admin_operations) {
            return new AdminOperationsFragment();
        } else if (menuId == R.id.nav_admin_audit) {
            return new AdminAuditFragment();
        } else if (menuId == R.id.nav_profile) {
            return new ProfileFragment();
        }
        return null;
    }

    private void showFragment(Fragment fragment, String title, int tabId) {
        selectedTabId = tabId;
        headerTitle.setText(title);
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SELECTED_TAB, selectedTabId);
    }

    @Override
    public ApiService getApiService() {
        return apiService;
    }

    @Override
    public TokenManager getTokenManager() {
        return tokenManager;
    }

    @Override
    public void handleUnauthorized() {
        finishLogout();
    }

    @Override
    public void navigateToTab(int menuItemId) {
        if (bottomNav != null && bottomNav.getMenu().findItem(menuItemId) != null) {
            bottomNav.setSelectedItemId(menuItemId);
        }
    }

    @Override
    public void requestLogoutConfirmation() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Sign Out")
                .setMessage("Sign out of SecureRoute and revoke your current JWT session?")
                .setPositiveButton("Sign Out", (d, w) -> performLogout())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performLogout() {
        callTracker.enqueue(apiService.logout(), new CallTracker.ResultHandler<>() {
            @Override
            public void onResult(Response<Void> response) {
                finishLogout();
            }

            @Override
            public void onFailure(Throwable t) {
                finishLogout();
            }
        });
    }

    private void finishLogout() {
        tokenManager.clear();
        redirectToLogin();
    }

    private void redirectToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    public static boolean isSessionExpiredStatus(int statusCode) {
        return statusCode == 401;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        callTracker.dispose();
    }
}
