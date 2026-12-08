package com.secureroute.backend.audit;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AuditDtos {

    private AuditDtos() {}

    public record AuditEventResponse(
            long sequenceNumber,
            UUID eventId,
            UUID actorId,
            String actorRole,
            Instant eventTimestamp,
            String entityType,
            String entityId,
            String action,
            Object previousValue,
            Object newValue,
            String correlationId,
            String prevHash,
            String eventHash
    ) {}

    public record AuditPageResponse(
            List<AuditEventResponse> events,
            int page,
            int size,
            long totalElements
    ) {}

    public record AuditVerificationResponse(
            boolean valid,
            long totalEvents,
            Long brokenAtSequence,
            String message
    ) {}
}
