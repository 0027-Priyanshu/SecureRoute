package com.example.secureroute.ui.admin;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.secureroute.R;
import com.example.secureroute.data.model.AdminModels.CreateUserRequest;
import com.example.secureroute.data.model.AdminModels.UpdateUserRoleRequest;
import com.example.secureroute.data.model.AdminModels.UpdateUserStatusRequest;
import com.example.secureroute.data.model.AuthModels.UserDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.adapter.UserAdapter;
import com.example.secureroute.ui.common.SessionHost;
import com.example.secureroute.ui.common.ViewStateHelper;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.CallTracker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import retrofit2.Response;

public class AdminUsersFragment extends Fragment {

    private static final int PAGE_SIZE = 15;
    private static final Pattern PASSWORD_POLICY = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{10,100}$"
    );
    private static final String[][] ROLE_FILTERS = {
            {"All", null},
            {"Customer", "CUSTOMER"},
            {"Dispatcher", "DISPATCHER"},
            {"Agent", "DELIVERY_AGENT"},
            {"Admin", "ADMIN"}
    };
    private static final String[] ALL_ROLES = {"CUSTOMER", "DISPATCHER", "DELIVERY_AGENT", "ADMIN"};

    private SessionHost host;
    private final CallTracker callTracker = new CallTracker();

    private SwipeRefreshLayout swipeRefresh;
    private ViewStateHelper stateHelper;
    private UserAdapter adapter;
    private TextView countLabel;
    private MaterialButton loadMoreButton;
    private String selectedRole = null;
    private String currentSearch = "";
    private int currentPage = 0;
    private final List<UserDto> accumulated = new ArrayList<>();

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof SessionHost) {
            host = (SessionHost) context;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_list_screen, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        callTracker.reset();

        swipeRefresh = view.findViewById(R.id.list_swipe_refresh);
        stateHelper = new ViewStateHelper(view);
        countLabel = view.findViewById(R.id.list_count_label);
        loadMoreButton = view.findViewById(R.id.list_load_more_button);
        TextInputLayout searchLayout = view.findViewById(R.id.list_search_layout);
        TextInputEditText searchInput = view.findViewById(R.id.list_search_input);
        ChipGroup chipGroup = view.findViewById(R.id.list_chip_group);
        RecyclerView recycler = view.findViewById(R.id.list_recycler);
        FloatingActionButton fab = view.findViewById(R.id.list_fab);

        searchLayout.setHint("Search name or email");
        fab.setVisibility(View.VISIBLE);
        fab.setContentDescription("Create User");
        fab.setOnClickListener(v -> showCreateUserDialog());

        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new UserAdapter(this::showManageUserDialog);
        recycler.setAdapter(adapter);

        for (int i = 0; i < ROLE_FILTERS.length; i++) {
            Chip chip = new Chip(requireContext());
            chip.setId(View.generateViewId());
            chip.setText(ROLE_FILTERS[i][0]);
            chip.setCheckable(true);
            chip.setChecked(i == 0);
            chip.setTag(ROLE_FILTERS[i][1]);
            chipGroup.addView(chip);
        }

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                View checked = group.findViewById(checkedIds.get(0));
                selectedRole = checked != null ? (String) checked.getTag() : null;
                loadUsers(true);
            }
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                currentSearch = v.getText() != null ? v.getText().toString().trim() : "";
                loadUsers(true);
                return true;
            }
            return false;
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String next = s != null ? s.toString().trim() : "";
                if (!next.equals(currentSearch)) {
                    currentSearch = next;
                    loadUsers(true);
                }
            }
        });

        swipeRefresh.setOnRefreshListener(() -> loadUsers(true));
        loadMoreButton.setOnClickListener(v -> loadUsers(false));
        loadUsers(true);
    }

    private void showCreateUserDialog() {
        if (host == null) {
            return;
        }
        View form = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_user, null);
        TextInputEditText nameInput = form.findViewById(R.id.dialog_user_name);
        TextInputEditText emailInput = form.findViewById(R.id.dialog_user_email);
        TextInputEditText passwordInput = form.findViewById(R.id.dialog_user_password);
        Spinner roleSpinner = form.findViewById(R.id.dialog_user_role_spinner);

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                ALL_ROLES
        );
        roleSpinner.setAdapter(spinnerAdapter);
        roleSpinner.setSelection(2); // Default DELIVERY_AGENT

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Create Staff / User Account")
                .setView(form)
                .setPositiveButton("Create User", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String fullName = nameInput.getText() != null ? nameInput.getText().toString().trim() : "";
            String email = emailInput.getText() != null ? emailInput.getText().toString().trim() : "";
            String password = passwordInput.getText() != null ? passwordInput.getText().toString() : "";
            String role = (String) roleSpinner.getSelectedItem();

            if (fullName.length() < 2) {
                nameInput.setError("Full name must be at least 2 characters");
                return;
            }
            if (email.isEmpty() || !email.contains("@")) {
                emailInput.setError("Valid email is required");
                return;
            }
            if (!PASSWORD_POLICY.matcher(password).matches()) {
                passwordInput.setError("10+ chars with upper, lower, digit, and symbol");
                return;
            }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            callTracker.enqueue(
                    host.getApiService().createUser(new CreateUserRequest(email, fullName, password, role)),
                    new CallTracker.ResultHandler<>() {
                        @Override
                        public void onResult(Response<UserDto> response) {
                            if (!isAdded()) {
                                return;
                            }
                            if (response.code() == 401) {
                                dialog.dismiss();
                                host.handleUnauthorized();
                                return;
                            }
                            if (response.isSuccessful()) {
                                dialog.dismiss();
                                Toast.makeText(requireContext(), "User created", Toast.LENGTH_SHORT).show();
                                loadUsers(true);
                            } else {
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                Toast.makeText(requireContext(), ApiErrorParser.fromResponse(response), Toast.LENGTH_LONG).show();
                            }
                        }

                        @Override
                        public void onFailure(Throwable t) {
                            if (!isAdded()) {
                                return;
                            }
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                        }
                    }
            );
        }));
        dialog.show();
    }

    private void showManageUserDialog(UserDto user) {
        if (host == null) {
            return;
        }
        String statusAction = user.active ? "Deactivate Account" : "Activate Account";
        CharSequence[] options = {
                "Change Role (Current: " + user.role + ")",
                statusAction
        };

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(user.fullName)
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        showRolePickerDialog(user);
                    } else {
                        toggleUserStatus(user);
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showRolePickerDialog(UserDto user) {
        int currentIndex = 0;
        for (int i = 0; i < ALL_ROLES.length; i++) {
            if (ALL_ROLES[i].equals(user.role)) {
                currentIndex = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Assign Role • " + user.fullName)
                .setSingleChoiceItems(ALL_ROLES, currentIndex, (d, which) -> {
                    String newRole = ALL_ROLES[which];
                    d.dismiss();
                    if (!newRole.equals(user.role)) {
                        callTracker.enqueue(
                                host.getApiService().updateUserRole(user.id, new UpdateUserRoleRequest(newRole)),
                                new CallTracker.ResultHandler<>() {
                                    @Override
                                    public void onResult(Response<UserDto> response) {
                                        if (!isAdded()) {
                                            return;
                                        }
                                        if (response.code() == 401) {
                                            host.handleUnauthorized();
                                            return;
                                        }
                                        if (response.isSuccessful()) {
                                            Toast.makeText(requireContext(), "Role updated to " + newRole, Toast.LENGTH_SHORT).show();
                                            loadUsers(true);
                                        } else {
                                            Toast.makeText(requireContext(), ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                                        }
                                    }

                                    @Override
                                    public void onFailure(Throwable t) {
                                        if (isAdded()) {
                                            Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                }
                        );
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void toggleUserStatus(UserDto user) {
        boolean targetActive = !user.active;
        callTracker.enqueue(
                host.getApiService().updateUserStatus(user.id, new UpdateUserStatusRequest(targetActive)),
                new CallTracker.ResultHandler<>() {
                    @Override
                    public void onResult(Response<UserDto> response) {
                        if (!isAdded()) {
                            return;
                        }
                        if (response.code() == 401) {
                            host.handleUnauthorized();
                            return;
                        }
                        if (response.isSuccessful()) {
                            Toast.makeText(
                                    requireContext(),
                                    targetActive ? "User activated" : "User deactivated",
                                    Toast.LENGTH_SHORT
                            ).show();
                            loadUsers(true);
                        } else {
                            Toast.makeText(requireContext(), ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onFailure(Throwable t) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                        }
                    }
                }
        );
    }

    private void loadUsers(boolean reset) {
        if (host == null) {
            return;
        }
        if (reset) {
            currentPage = 0;
            if (accumulated.isEmpty()) {
                stateHelper.showLoading("Loading user directory...");
            }
        } else {
            currentPage++;
        }
        swipeRefresh.setRefreshing(true);
        callTracker.cancelAll();
        callTracker.enqueue(
                host.getApiService().listUsersPaged(
                        selectedRole,
                        null,
                        currentSearch.isEmpty() ? null : currentSearch,
                        currentPage,
                        PAGE_SIZE
                ),
                new CallTracker.ResultHandler<>() {
                    @Override
                    public void onResult(Response<PageResult<UserDto>> response) {
                        if (!isAdded()) {
                            return;
                        }
                        swipeRefresh.setRefreshing(false);
                        if (response.code() == 401) {
                            host.handleUnauthorized();
                            return;
                        }
                        if (response.isSuccessful() && response.body() != null) {
                            PageResult<UserDto> page = response.body();
                            if (reset) {
                                accumulated.clear();
                            }
                            if (page.items != null) {
                                accumulated.addAll(page.items);
                            }
                            adapter.submitList(new ArrayList<>(accumulated));
                            countLabel.setText("Showing " + accumulated.size() + " of " + page.totalElements + " users");
                            loadMoreButton.setVisibility(page.page + 1 < page.totalPages ? View.VISIBLE : View.GONE);
                            if (accumulated.isEmpty()) {
                                stateHelper.showEmpty("No Users Found", "Try clearing filters or create a new user.");
                            } else {
                                stateHelper.hide();
                            }
                        } else if (accumulated.isEmpty()) {
                            stateHelper.showError(ApiErrorParser.fromResponse(response), () -> loadUsers(true));
                        } else {
                            Toast.makeText(requireContext(), ApiErrorParser.fromResponse(response), Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onFailure(Throwable t) {
                        if (!isAdded()) {
                            return;
                        }
                        swipeRefresh.setRefreshing(false);
                        if (accumulated.isEmpty()) {
                            stateHelper.showError(ApiErrorParser.fromThrowable(t), () -> loadUsers(true));
                        } else {
                            Toast.makeText(requireContext(), ApiErrorParser.fromThrowable(t), Toast.LENGTH_SHORT).show();
                        }
                    }
                }
        );
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        callTracker.dispose();
    }
}
