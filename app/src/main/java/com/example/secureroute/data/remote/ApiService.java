package com.example.secureroute.data.remote;

import com.example.secureroute.data.model.AdminModels.*;
import com.example.secureroute.data.model.AuthModels.*;
import com.example.secureroute.data.model.DeliveryModels.*;
import com.example.secureroute.data.model.OrderModels.*;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;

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

    @POST("api/orders")
    Call<OrderDto> createOrder(@Body CreateOrderRequest request);

    @POST("api/orders/{id}/cancel")
    Call<OrderDto> cancelOrder(@Path("id") String orderId, @Body CancelOrderRequest request);

    @GET("api/deliveries")
    Call<List<DeliveryDto>> listDeliveries();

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

    @GET("api/admin/users")
    Call<List<UserDto>> listUsers();

    @PATCH("api/admin/users/{id}/status")
    Call<UserDto> updateUserStatus(@Path("id") String userId, @Body UpdateUserStatusRequest request);

    @PATCH("api/admin/users/{id}/role")
    Call<UserDto> updateUserRole(@Path("id") String userId, @Body UpdateUserRoleRequest request);
}
