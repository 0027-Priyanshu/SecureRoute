package com.example.secureroute.data.remote;

import com.example.secureroute.data.model.AdminModels.*;
import com.example.secureroute.data.model.AuditModels.*;
import com.example.secureroute.data.model.AuthModels.*;
import com.example.secureroute.data.model.DeliveryModels.*;
import com.example.secureroute.data.model.OrderModels.*;
import com.example.secureroute.data.model.PageResult;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface ApiService {

    @POST("api/auth/login")
    Call<AuthResponse> login(@Body LoginRequest request);

    @POST("api/auth/register")
    Call<AuthResponse> register(@Body RegisterRequest request);

    @POST("api/auth/logout")
    Call<Void> logout();

    @GET("api/auth/me")
    Call<UserDto> me();

    @GET("api/orders")
    Call<List<OrderDto>> listOrders();

    @GET("api/orders/paged")
    Call<PageResult<OrderDto>> listOrdersPaged(
            @Query("status") String status,
            @Query("search") String search,
            @Query("unassignedOnly") boolean unassignedOnly,
            @Query("page") int page,
            @Query("size") int size
    );

    @GET("api/orders/summary")
    Call<OrderDashboardSummary> getOrderSummary();

    @GET("api/orders/{id}")
    Call<OrderDto> getOrder(@Path("id") String orderId);

    @POST("api/orders")
    Call<OrderDto> createOrder(@Body CreateOrderRequest request);

    @PUT("api/orders/{id}")
    Call<OrderDto> updateOrder(@Path("id") String orderId, @Body UpdateOrderRequest request);

    @POST("api/orders/{id}/cancel")
    Call<OrderDto> cancelOrder(@Path("id") String orderId, @Body CancelOrderRequest request);

    @GET("api/deliveries")
    Call<List<DeliveryDto>> listDeliveries();

    @GET("api/deliveries/paged")
    Call<PageResult<DeliveryDto>> listDeliveriesPaged(
            @Query("status") String status,
            @Query("search") String search,
            @Query("page") int page,
            @Query("size") int size
    );

    @GET("api/deliveries/summary")
    Call<DeliveryDashboardSummary> getDeliverySummary();

    @GET("api/deliveries/agents")
    Call<List<AgentOptionDto>> listAvailableAgents();

    @GET("api/deliveries/{id}")
    Call<DeliveryDto> getDelivery(@Path("id") String deliveryId);

    @POST("api/deliveries")
    Call<DeliveryDto> createDelivery(@Body CreateDeliveryRequest request);

    @POST("api/deliveries/{id}/assign")
    Call<DeliveryDto> assignDelivery(@Path("id") String deliveryId, @Body AssignDeliveryRequest request);

    @POST("api/deliveries/{id}/reassign")
    Call<DeliveryDto> reassignDelivery(@Path("id") String deliveryId, @Body AssignDeliveryRequest request);

    @PATCH("api/deliveries/{id}/status")
    Call<DeliveryDto> updateDeliveryStatus(@Path("id") String deliveryId, @Body UpdateDeliveryStatusRequest request);

    @POST("api/deliveries/{id}/complete")
    Call<DeliveryDto> completeDelivery(@Path("id") String deliveryId, @Body CompleteDeliveryRequest request);

    @POST("api/deliveries/{id}/fail")
    Call<DeliveryDto> failDelivery(@Path("id") String deliveryId, @Body FailDeliveryRequest request);

    @GET("api/admin/summary")
    Call<AdminDashboardSummary> getAdminSummary();

    @GET("api/admin/users")
    Call<List<UserDto>> listUsers();

    @GET("api/admin/users/paged")
    Call<PageResult<UserDto>> listUsersPaged(
            @Query("role") String role,
            @Query("active") Boolean active,
            @Query("search") String search,
            @Query("page") int page,
            @Query("size") int size
    );

    @POST("api/admin/users")
    Call<UserDto> createUser(@Body CreateUserRequest request);

    @PATCH("api/admin/users/{id}/status")
    Call<UserDto> updateUserStatus(@Path("id") String userId, @Body UpdateUserStatusRequest request);

    @PATCH("api/admin/users/{id}/role")
    Call<UserDto> updateUserRole(@Path("id") String userId, @Body UpdateUserRoleRequest request);

    @GET("api/admin/audit-events")
    Call<AuditPageResponse> listAuditEvents(
            @Query("entityType") String entityType,
            @Query("entityId") String entityId,
            @Query("action") String action,
            @Query("page") int page,
            @Query("size") int size
    );

    @GET("api/admin/audit-events/verify")
    Call<AuditVerificationResponse> verifyAuditChain();
}
