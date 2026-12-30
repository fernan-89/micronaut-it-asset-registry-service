package com.thinklab.domain.repository;

import com.thinklab.domain.model.Asset;
import com.thinklab.domain.model.Asset.AssetAuditEntry;
import com.thinklab.domain.model.Asset.AssetCategory;
import com.thinklab.domain.model.Asset.AssetStatus;
import com.thinklab.kit.page.Page;
import com.thinklab.kit.page.PageRequest;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.UUID;

/**
 * Outbound Port for Asset persistence operations (IT Asset Registry Service Domain).
 * Part of the pure Domain Layer.
 *
 * <p>ARCHITECTURAL RULE: Partial State Mutations (ADR-002). Monolithic save operations are reserved
 * for aggregate creation. Every state transition is a granular update that atomically appends its
 * forensic {@link AssetAuditEntry} to the ledger, so the audit trail can never diverge from state.
 *
 * <p>There is no {@code deleteById} — the terminal {@code control/decommission} Behavior Qualifier
 * transitions the Asset to {@link AssetStatus#DECOMMISSIONED} via {@link #updateStatus}, never a
 * physical deletion (ADR-013).
 */
public interface AssetRepository {

    Mono<Asset> create(Asset asset);

    Mono<Asset> findById(UUID id, UUID organisationId);

    /**
     * Tenant-scoped listing of Assets belonging to a given Organisation.
     * One part of the list, newest first, without the audit trail of each.
     *
     * @param organisationId the tenant boundary
     * @param status         optional status filter ({@code null} = any)
     * @param category       optional category filter ({@code null} = any)
     * @param search         optional piece of the name or of the serial number, in any case ({@code null} = any)
     */
    Mono<Page<Asset>> findAllByOrganisationId(UUID organisationId, AssetStatus status, AssetCategory category, String search, PageRequest part);

    /**
     * Every {@code update*} below is a <b>guarded write</b> (platform race audit): it applies only if the asset still has the status the caller read, the
     * {@code fromStatus} of the audit entry it carries; a miss is {@link com.thinklab.domain.exception.InvalidAssetStatusException} (409) when the asset
     * exists and {@link com.thinklab.domain.exception.AssetNotFoundException} when it does not.
     */
    Mono<Void> updateBasicInfo(UUID id, String name, Map<String, String> specifications, AssetAuditEntry auditEntry);

    Mono<Void> updateAssignment(UUID id, UUID assignedToUserId, UUID locationId, AssetAuditEntry auditEntry);

    Mono<Void> updateStatus(UUID id, AssetStatus status, AssetAuditEntry auditEntry);

    /**
     * Duplicate-prevention check, called explicitly from the use case before creating a new Asset.
     *
     * @return {@code true} if an Asset with this serial number already exists for this Organisation.
     */
    Mono<Boolean> existsByOrganisationIdAndSerialNumber(UUID organisationId, String serialNumber);
}
