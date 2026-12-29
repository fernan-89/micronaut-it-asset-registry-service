package com.thinklab.domain.exception;

import com.thinklab.infrastructure.adapter.out.persistence.entity.AssetDocument.AuditEntryDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertNull;

class ServiceGuardsTest {

    @Test
    @DisplayName("a persisted audit entry without statuses maps to a domain entry without statuses")
    void auditDocumentWithoutStatuses() {
        var domain = new AuditEntryDocument(Instant.now(), "NOTE", "op", null, null, "d").toDomain();

        assertNull(domain.fromStatus());
        assertNull(domain.toStatus());
    }
}
