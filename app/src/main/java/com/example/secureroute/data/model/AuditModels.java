package com.example.secureroute.data.model;

import com.google.gson.JsonElement;

import java.util.Collections;
import java.util.List;

public final class AuditModels {
    private AuditModels() {}

    public static class AuditEventDto {
        public long sequenceNumber;
        public String eventId;
        public String actorId;
        public String actorRole;
        public String eventTimestamp;
        public String entityType;
        public String entityId;
        public String action;
        public JsonElement previousValue;
        public JsonElement newValue;
        public String correlationId;
        public String prevHash;
        public String eventHash;
    }

    public static class AuditPageResponse {
        public List<AuditEventDto> events = Collections.emptyList();
        public int page;
        public int size;
        public long totalElements;
    }

    public static class AuditVerificationResponse {
        public boolean valid;
        public long totalEvents;
        public Long brokenAtSequence;
        public String message;
    }
}
