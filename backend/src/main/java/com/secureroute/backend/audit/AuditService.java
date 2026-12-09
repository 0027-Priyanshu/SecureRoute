package com.secureroute.backend.audit;

import com.secureroute.backend.audit.AuditDtos.*;
import com.secureroute.backend.security.UserPrincipal;
import org.slf4j.MDC;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class AuditService {

    public static final UUID SYSTEM_ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000000");
    public static final String GENESIS_HASH = "0".repeat(64);
    private static final long AUDIT_ADVISORY_LOCK_KEY = 728391042L;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuditService(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public record ActorContext(UUID actorId, String actorRole) {}

    public ActorContext resolveAuthenticatedActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof UserPrincipal principal) {
            return new ActorContext(principal.getId(), principal.getRole().name());
        }
        return new ActorContext(SYSTEM_ACTOR_ID, "ANONYMOUS");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID recordAuthenticated(
            String entityType,
            String entityId,
            String action,
            Object previousValue,
            Object newValue
    ) {
        ActorContext actor = resolveAuthenticatedActor();
        return recordInternal(actor.actorId(), actor.actorRole(), entityType, entityId, action, previousValue, newValue);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID recordActor(
            UUID actorId,
            String actorRole,
            String entityType,
            String entityId,
            String action,
            Object previousValue,
            Object newValue
    ) {
        return recordInternal(
                actorId != null ? actorId : SYSTEM_ACTOR_ID,
                actorRole != null ? actorRole : "SYSTEM",
                entityType,
                entityId,
                action,
                previousValue,
                newValue
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID recordSystem(
            String entityType,
            String entityId,
            String action,
            Object previousValue,
            Object newValue
    ) {
        return recordInternal(SYSTEM_ACTOR_ID, "SYSTEM", entityType, entityId, action, previousValue, newValue);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(
            UUID actorId,
            String actorRole,
            String entityType,
            String entityId,
            String action,
            Object previousValue,
            Object newValue
    ) {
        recordInternal(
                actorId != null ? actorId : SYSTEM_ACTOR_ID,
                actorRole != null ? actorRole : "ANONYMOUS",
                entityType,
                entityId,
                action,
                previousValue,
                newValue
        );
    }

    private UUID recordInternal(
            UUID actorId,
            String actorRole,
            String entityType,
            String entityId,
            String action,
            Object previousValue,
            Object newValue
    ) {
        // Serialize concurrent audit appends within PostgreSQL transaction scope.
        jdbc.getJdbcOperations().queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, AUDIT_ADVISORY_LOCK_KEY);

        String prevHash = jdbc.getJdbcOperations().query(
                "SELECT event_hash FROM audit_events ORDER BY sequence_number DESC LIMIT 1",
                rs -> rs.next() ? rs.getString("event_hash") : GENESIS_HASH
        );
        if (prevHash == null) {
            prevHash = GENESIS_HASH;
        }

        UUID eventId = UUID.randomUUID();
        Instant timestamp = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String correlationId = MDC.get("correlationId");

        String prevDbJson = toDbJson(previousValue);
        String newDbJson = toDbJson(newValue);
        String prevCanonical = toCanonicalJson(previousValue);
        String newCanonical = toCanonicalJson(newValue);
        String eventHash = computeHash(
                eventId, actorId, actorRole, timestamp,
                entityType, entityId, action,
                prevCanonical, newCanonical, correlationId, prevHash
        );

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("eventId", eventId)
                .addValue("actorId", actorId)
                .addValue("actorRole", actorRole)
                .addValue("eventTimestamp", Timestamp.from(timestamp))
                .addValue("entityType", entityType)
                .addValue("entityId", entityId)
                .addValue("action", action)
                .addValue("previousValue", prevDbJson)
                .addValue("newValue", newDbJson)
                .addValue("correlationId", correlationId)
                .addValue("prevHash", prevHash)
                .addValue("eventHash", eventHash);

        jdbc.update("""
                INSERT INTO audit_events (
                    event_id, actor_id, actor_role, event_timestamp,
                    entity_type, entity_id, action,
                    previous_value, new_value, correlation_id,
                    prev_hash, event_hash
                ) VALUES (
                    :eventId, :actorId, :actorRole, :eventTimestamp,
                    :entityType, :entityId, :action,
                    CAST(:previousValue AS jsonb), CAST(:newValue AS jsonb), :correlationId,
                    :prevHash, :eventHash
                )
                """, params);

        return eventId;
    }

    @Transactional(readOnly = true)
    public AuditPageResponse queryEvents(
            String entityType,
            String entityId,
            UUID actorId,
            Instant from,
            Instant to,
            int page,
            int size
    ) {
        return queryEvents(entityType, entityId, actorId, null, from, to, page, size);
    }

    @Transactional(readOnly = true)
    public AuditPageResponse queryEvents(
            String entityType,
            String entityId,
            UUID actorId,
            String action,
            Instant from,
            Instant to,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        MapSqlParameterSource params = new MapSqlParameterSource();

        if (entityType != null && !entityType.isBlank()) {
            where.append(" AND entity_type = :entityType");
            params.addValue("entityType", entityType.trim().toUpperCase(Locale.ROOT));
        }
        if (entityId != null && !entityId.isBlank()) {
            where.append(" AND entity_id = :entityId");
            params.addValue("entityId", entityId.trim());
        }
        if (actorId != null) {
            where.append(" AND actor_id = :actorId");
            params.addValue("actorId", actorId);
        }
        if (action != null && !action.isBlank()) {
            where.append(" AND action = :action");
            params.addValue("action", action.trim().toUpperCase(Locale.ROOT));
        }
        if (from != null) {
            where.append(" AND event_timestamp >= :fromTs");
            params.addValue("fromTs", Timestamp.from(from));
        }
        if (to != null) {
            where.append(" AND event_timestamp <= :toTs");
            params.addValue("toTs", Timestamp.from(to));
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_events" + where, params, Long.class);
        params.addValue("limit", safeSize);
        params.addValue("offset", (long) safePage * safeSize);

        List<AuditEventResponse> events = jdbc.query(
                """
                SELECT sequence_number, event_id, actor_id, actor_role, event_timestamp,
                       entity_type, entity_id, action,
                       previous_value::text AS previous_value,
                       new_value::text AS new_value,
                       correlation_id, prev_hash, event_hash
                FROM audit_events
                """ + where + " ORDER BY sequence_number DESC LIMIT :limit OFFSET :offset",
                params,
                (rs, rowNum) -> mapRow(rs)
        );

        return new AuditPageResponse(events, safePage, safeSize, total != null ? total : 0L);
    }

    @Transactional(readOnly = true)
    public AuditVerificationResponse verifyChain() {
        return jdbc.getJdbcOperations().query(
                """
                SELECT sequence_number, event_id, actor_id, actor_role, event_timestamp,
                       entity_type, entity_id, action,
                       previous_value::text AS previous_value,
                       new_value::text AS new_value,
                       correlation_id, prev_hash, event_hash
                FROM audit_events
                ORDER BY sequence_number ASC
                """,
                rs -> {
                    String expectedPrev = GENESIS_HASH;
                    long count = 0;
                    while (rs.next()) {
                        count++;
                        AuditEventResponse ev = mapRow(rs);
                        if (!expectedPrev.equals(ev.prevHash())) {
                            return new AuditVerificationResponse(false, count, ev.sequenceNumber(), "Broken prev_hash linkage");
                        }
                        String prevJson = toCanonicalJson(ev.previousValue());
                        String newJson = toCanonicalJson(ev.newValue());
                        String recomputed = computeHash(
                                ev.eventId(), ev.actorId(), ev.actorRole(), ev.eventTimestamp(),
                                ev.entityType(), ev.entityId(), ev.action(),
                                prevJson, newJson, ev.correlationId(), ev.prevHash()
                        );
                        if (!recomputed.equals(ev.eventHash())) {
                            return new AuditVerificationResponse(false, count, ev.sequenceNumber(), "Hash mismatch detected");
                        }
                        expectedPrev = ev.eventHash();
                    }
                    return new AuditVerificationResponse(true, count, null, "All audit events verified");
                }
        );
    }

    private AuditEventResponse mapRow(ResultSet rs) throws SQLException {
        String prevRaw = rs.getString("previous_value");
        String newRaw = rs.getString("new_value");
        return new AuditEventResponse(
                rs.getLong("sequence_number"),
                rs.getObject("event_id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getString("actor_role"),
                rs.getTimestamp("event_timestamp").toInstant().truncatedTo(ChronoUnit.MICROS),
                rs.getString("entity_type"),
                rs.getString("entity_id"),
                rs.getString("action"),
                parseJson(prevRaw),
                parseJson(newRaw),
                rs.getString("correlation_id"),
                rs.getString("prev_hash"),
                rs.getString("event_hash")
        );
    }

    private Object parseJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return objectMapper.readValue(raw, Object.class);
    }

    private String toDbJson(Object value) {
        if (value == null) {
            return null;
        }
        return objectMapper.writeValueAsString(value);
    }

    private String toCanonicalJson(Object value) {
        if (value == null) {
            return null;
        }
        Object normalized = canonicalize(value instanceof String s ? parseJson(s) : value);
        return objectMapper.writeValueAsString(normalized);
    }

    @SuppressWarnings("unchecked")
    private Object canonicalize(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                sorted.put(String.valueOf(e.getKey()), canonicalize(e.getValue()));
            }
            return sorted;
        }
        if (value instanceof Collection<?> col) {
            List<Object> list = new ArrayList<>(col.size());
            for (Object item : col) {
                list.add(canonicalize(item));
            }
            return list;
        }
        if (value instanceof Number n) {
            return new java.math.BigDecimal(n.toString()).stripTrailingZeros().toPlainString();
        }
        return value;
    }

    private String computeHash(
            UUID eventId,
            UUID actorId,
            String actorRole,
            Instant timestamp,
            String entityType,
            String entityId,
            String action,
            String prevJson,
            String newJson,
            String correlationId,
            String prevHash
    ) {
        try {
            Instant ts = timestamp.truncatedTo(ChronoUnit.MICROS);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String payload = String.join("|",
                    eventId.toString(),
                    actorId.toString(),
                    actorRole,
                    ts.getEpochSecond() + ":" + (ts.getNano() / 1000),
                    entityType,
                    entityId,
                    action,
                    prevJson != null ? prevJson : "NULL",
                    newJson != null ? newJson : "NULL",
                    correlationId != null ? correlationId : "NULL",
                    prevHash
            );
            byte[] hash = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to compute audit event hash", e);
        }
    }
}
