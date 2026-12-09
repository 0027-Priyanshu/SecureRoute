package com.example.secureroute;

import com.example.secureroute.data.model.AuditModels.AuditPageResponse;
import com.example.secureroute.data.model.AuditModels.AuditVerificationResponse;
import com.example.secureroute.data.model.DeliveryModels.AgentOptionDto;
import com.example.secureroute.data.model.OrderModels.OrderDashboardSummary;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.junit.Test;

import java.lang.reflect.Type;
import java.net.SocketTimeoutException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class UiHelpersAndModelsTest {

    @Test
    public void apiErrorParserExtractsBackendJsonAndHandlesStatusFallbacks() {
        String json = "{\"error\":\"Validation failed\",\"details\":[\"weightKg must be >= 0.1\"]}";
        assertEquals(
                "Validation failed: weightKg must be >= 0.1",
                ApiErrorParser.parseErrorMessage(400, json)
        );
        assertTrue(ApiErrorParser.parseErrorMessage(429, null).contains("Too many attempts"));
        assertTrue(ApiErrorParser.parseErrorMessage(401, "").contains("Session expired"));
        assertTrue(ApiErrorParser.fromThrowable(new SocketTimeoutException("timeout")).contains("timed out"));
    }

    @Test
    public void statusStyleHelperMapsStatusesAndRoles() {
        assertEquals("Picked Up", StatusStyleHelper.resolve("PICKED_UP").label);
        assertEquals("Pending Assignment", StatusStyleHelper.resolve("PENDING_ASSIGNMENT").label);
        assertEquals("Delivery Agent", StatusStyleHelper.resolve("DELIVERY_AGENT").label);
        assertEquals("Delivered", StatusStyleHelper.resolve("DELIVERED").label);
    }

    @Test
    public void dateTimeHelperFormatsIsoTimestampsSafely() {
        String formatted = DateTimeHelper.formatFull("2026-12-09T08:30:45.123456Z");
        assertNotNull(formatted);
        assertFalse(formatted.equals("2026-12-09T08:30:45.123456Z"));
        assertEquals("—", DateTimeHelper.formatShort(null));
    }

    @Test
    public void gsonParsesPagedOrdersSummaryAgentsAndAuditResponses() {
        Gson gson = new Gson();

        Type orderPageType = new TypeToken<PageResult<OrderDto>>() {}.getType();
        PageResult<OrderDto> orderPage = gson.fromJson(
                "{\"items\":[{\"id\":\"o1\",\"trackingCode\":\"SR-1001\",\"status\":\"IN_DELIVERY\","
                        + "\"delivery\":{\"id\":\"d1\",\"status\":\"IN_TRANSIT\",\"pickedUpAt\":\"2026-12-09T08:00:00Z\"}}],"
                        + "\"page\":0,\"size\":15,\"totalElements\":1,\"totalPages\":1}",
                orderPageType
        );
        assertEquals(1, orderPage.items.size());
        assertEquals("IN_TRANSIT", orderPage.items.get(0).delivery.status);

        OrderDashboardSummary summary = gson.fromJson(
                "{\"totalOrders\":6,\"unassignedCount\":1,\"deliveredCount\":1}",
                OrderDashboardSummary.class
        );
        assertEquals(6L, summary.totalOrders);
        assertEquals(1L, summary.unassignedCount);

        AgentOptionDto agent = gson.fromJson(
                "{\"id\":\"a1\",\"fullName\":\"Ravi Kumar\",\"email\":\"agent1@secureroute.local\",\"activeDeliveryCount\":2}",
                AgentOptionDto.class
        );
        assertEquals(2L, agent.activeDeliveryCount);

        AuditPageResponse auditPage = gson.fromJson(
                "{\"events\":[{\"sequenceNumber\":1,\"action\":\"ORDER_CREATED\",\"entityType\":\"ORDER\"}],\"page\":0,\"size\":20,\"totalElements\":1}",
                AuditPageResponse.class
        );
        assertEquals("ORDER_CREATED", auditPage.events.get(0).action);

        AuditVerificationResponse verify = gson.fromJson(
                "{\"valid\":true,\"totalEvents\":12,\"brokenAtSequence\":null,\"message\":\"All audit events verified\"}",
                AuditVerificationResponse.class
        );
        assertTrue(verify.valid);
        assertEquals(12L, verify.totalEvents);
    }
}
