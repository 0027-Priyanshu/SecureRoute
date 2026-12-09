package com.example.secureroute.ui.common;

import com.example.secureroute.data.local.TokenManager;
import com.example.secureroute.data.remote.ApiService;

public interface SessionHost {
    ApiService getApiService();
    TokenManager getTokenManager();
    void handleUnauthorized();
    void navigateToTab(int menuItemId);
    void requestLogoutConfirmation();
}
