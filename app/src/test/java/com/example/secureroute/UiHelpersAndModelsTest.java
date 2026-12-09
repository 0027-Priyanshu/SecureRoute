package com.example.secureroute;

import com.example.secureroute.data.model.AuditModels.AuditPageResponse;
import com.example.secureroute.data.model.AuditModels.AuditVerificationResponse;
import com.example.secureroute.data.model.DeliveryModels.AgentOptionDto;
import com.example.secureroute.data.model.DeliveryModels.DeliveryDto;
import com.example.secureroute.data.model.OrderModels.DeliverySummaryDto;
import com.example.secureroute.data.model.OrderModels.OrderDashboardSummary;
import com.example.secureroute.data.model.OrderModels.OrderDto;
import com.example.secureroute.data.model.PageResult;
import com.example.secureroute.ui.admin.AdminAuditFragment;
import com.example.secureroute.ui.common.AgentPickerDialog;
import com.example.secureroute.ui.common.TimelineRenderer;
import com.example.secureroute.ui.common.TimelineRenderer.StepState;
import com.example.secureroute.ui.detail.DeliveryDetailActivity;
import com.example.secureroute.ui.detail.OrderDetailActivity;
import com.example.secureroute.util.ApiErrorParser;
import com.example.secureroute.util.DateTimeHelper;
import com.example.secureroute.util.SearchDebounceHelper;
import com.example.secureroute.util.StatusStyleHelper;
import com.google.gson.Gson;
import com.google.gson.JsonNull;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import org.junit.Test;

import java.lang.reflect.Type;
import java.net.SocketTimeoutException;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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

    @Test
    public void auditSnapshotFormatterHandlesNullAndPreservesExactJsonFields() {
        Gson pretty = AdminAuditFragment.createPrettyAuditGson();
        assertNull(AdminAuditFragment.formatSnapshotJson(null, pretty));
        assertNull(AdminAuditFragment.formatSnapshotJson(JsonNull.INSTANCE, pretty));

        String raw = "{\"status\":\"IN_TRANSIT\",\"assignedAgentId\":\"u1\",\"failureReason\":null}";
        String formatted = AdminAuditFragment.formatSnapshotJson(JsonParser.parseString(raw), pretty);
        assertNotNull(formatted);
        assertTrue(formatted.contains("\n"));
        assertTrue(formatted.contains("\"status\": \"IN_TRANSIT\""));
        assertTrue(formatted.contains("\"failureReason\": null"));
    }

    @Test
    public void orderTimelineStepsDistinguishCompletedCurrentUpcomingAndCancelled() {
        OrderDto inTransitOrder = new OrderDto();
        inTransitOrder.status = "IN_DELIVERY";
        inTransitOrder.customerEmail = "customer@secureroute.local";
        inTransitOrder.createdAt = "2026-12-09T08:00:00Z";
        inTransitOrder.delivery = new DeliverySummaryDto();
        inTransitOrder.delivery.status = "IN_TRANSIT";
        inTransitOrder.delivery.createdAt = "2026-12-09T08:05:00Z";
        inTransitOrder.delivery.assignedAt = "2026-12-09T08:06:00Z";
        inTransitOrder.delivery.assignedAgentName = "Ravi Kumar";
        inTransitOrder.delivery.pickedUpAt = "2026-12-09T08:20:00Z";
        inTransitOrder.delivery.inTransitAt = "2026-12-09T08:30:00Z";

        List<TimelineRenderer.Step> transitSteps = OrderDetailActivity.buildTimelineSteps(inTransitOrder);
        assertEquals(6, transitSteps.size());
        assertEquals(StepState.COMPLETED, transitSteps.get(0).state);
        assertEquals(StepState.COMPLETED, transitSteps.get(1).state);
        assertEquals(StepState.COMPLETED, transitSteps.get(2).state);
        assertEquals(StepState.COMPLETED, transitSteps.get(3).state);
        assertEquals(StepState.CURRENT, transitSteps.get(4).state);
        assertEquals(StepState.UPCOMING, transitSteps.get(5).state);
        assertNull(transitSteps.get(5).timestamp);

        OrderDto cancelledOrder = new OrderDto();
        cancelledOrder.status = "CANCELLED";
        cancelledOrder.customerEmail = "customer@secureroute.local";
        cancelledOrder.notes = "Customer rescheduled";
        cancelledOrder.createdAt = "2026-12-09T08:00:00Z";
        cancelledOrder.updatedAt = "2026-12-09T08:10:00Z";

        List<TimelineRenderer.Step> cancelledSteps = OrderDetailActivity.buildTimelineSteps(cancelledOrder);
        assertEquals(2, cancelledSteps.size());
        assertEquals(StepState.COMPLETED, cancelledSteps.get(0).state);
        assertEquals(StepState.TERMINAL_ERROR, cancelledSteps.get(1).state);
        assertEquals("Order Cancelled", cancelledSteps.get(1).title);
    }

    @Test
    public void deliveryOwnershipValidationAndQueryNormalizationWorkSafely() {
        DeliveryDto delivery = new DeliveryDto();
        delivery.assignedAgentId = "agent-1";

        assertTrue(DeliveryDetailActivity.isAgentAllowedToAct(delivery, "DELIVERY_AGENT", "agent-1"));
        assertFalse(DeliveryDetailActivity.isAgentAllowedToAct(delivery, "DELIVERY_AGENT", "agent-2"));
        assertFalse(DeliveryDetailActivity.isAgentAllowedToAct(delivery, "DISPATCHER", "disp-1"));
        assertTrue(DeliveryDetailActivity.isAgentAllowedToAct(delivery, "ADMIN", "admin-1"));

        assertNotNull(DeliveryDetailActivity.validateRequiredInput("   ", "Required"));
        assertNull(DeliveryDetailActivity.validateRequiredInput("Signed by Priya", "Required"));

        assertEquals("", SearchDebounceHelper.normalizeQuery(null));
        assertEquals("SR-100", SearchDebounceHelper.normalizeQuery("  SR-100  "));

        AgentOptionDto opt = new AgentOptionDto();
        opt.fullName = "Ravi Kumar";
        opt.email = "agent1@secureroute.local";
        opt.activeDeliveryCount = 1;
        assertTrue(AgentPickerDialog.formatAgentLabel(opt).contains("1 active delivery"));
    }
}
