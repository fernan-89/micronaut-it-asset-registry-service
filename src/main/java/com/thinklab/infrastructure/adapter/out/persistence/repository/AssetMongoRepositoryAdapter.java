package com.thinklab.infrastructure.adapter.out.persistence.repository;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import com.mongodb.reactivestreams.client.MongoCollection;
import com.thinklab.domain.exception.AssetNotFoundException;
import com.thinklab.domain.exception.InvalidAssetStatusException;
import com.thinklab.domain.exception.DuplicateAssetException;
import com.thinklab.domain.model.Asset;
import com.thinklab.domain.model.Asset.AssetAuditEntry;
import com.thinklab.domain.model.Asset.AssetCategory;
import com.thinklab.domain.model.Asset.AssetStatus;
import com.thinklab.domain.repository.AssetRepository;
import com.thinklab.infrastructure.adapter.out.persistence.entity.AssetDocument;
import com.thinklab.infrastructure.adapter.out.persistence.entity.AssetDocument.AssetPersistenceMapper;
import com.thinklab.infrastructure.adapter.out.persistence.entity.AssetDocument.AuditEntryDocument;
import com.thinklab.kit.data.ListOrder;
import com.thinklab.kit.data.MongoFailures;
import com.thinklab.kit.data.MongoPages;
import com.thinklab.kit.data.ServiceDatabase;
import com.thinklab.kit.page.Page;
import com.thinklab.kit.page.PageRequest;
import jakarta.inject.Singleton;
import org.bson.conversions.Bson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * MongoDB Reactive Repository Adapter.
 * Implements the pure Domain Port using the low-level Reactive Streams MongoDB Driver and strictly
 * enforces Partial State Mutations: every transition is a single atomic {@code $set} + {@code $push}
 * that also appends the forensic audit entry, so state and ledger can never diverge.
 */
@Singleton
public class AssetMongoRepositoryAdapter implements AssetRepository {

    private static final Logger log = LoggerFactory.getLogger(AssetMongoRepositoryAdapter.class);
    static final String COLLECTION_NAME = "assets";
    static final ListOrder<AssetDocument> NEWEST_FIRST = ListOrder.descending("createdAt", AssetDocument::getCreatedAt, AssetDocument::getId);
    private static final String FIELD_ID = "_id";
    private static final String FIELD_UPDATED_AT = "updatedAt";
    private static final String FIELD_AUDIT_TRAIL = "auditTrail";

    private final ServiceDatabase database;

    public AssetMongoRepositoryAdapter(ServiceDatabase database) {
        this.database = database;
    }

    private MongoCollection<AssetDocument> getCollection() {
        return database.collection(COLLECTION_NAME, AssetDocument.class);
    }

    @Override
    public Mono<Asset> create(Asset asset) {
        log.debug("[PERSISTENCE] Monolithic create for Asset Aggregate: {}", asset.getId());

        AssetDocument document = AssetPersistenceMapper.toDocument(asset);

        return Mono.from(getCollection().insertOne(document))
                .doOnSuccess(result -> log.debug("[PERSISTENCE] Aggregate successfully created in MongoDB"))
                .map(result -> asset)
                .onErrorMap(e -> MongoFailures.isDuplicateKey(e, AssetIndexes.SERIAL_NUMBER), e -> new DuplicateAssetException(String.format(
                        "An Asset already exists for organisation [%s] and serial number [%s].",
                        asset.getOrganisationId(), asset.getSerialNumber())));
    }

    @Override
    public Mono<Asset> findById(UUID id, UUID organisationId) {
        log.debug("[PERSISTENCE] Fetching Asset Aggregate by ID: {}", id);

        return Mono.from(getCollection().find(Filters.and(Filters.eq(FIELD_ID, id), Filters.eq("organisationId", organisationId))).first())
                .map(AssetPersistenceMapper::toDomain);
    }

    @Override
    public Mono<Page<Asset>> findAllByOrganisationId(UUID organisationId, AssetStatus status, AssetCategory category, String search, PageRequest part) {
        log.debug("[PERSISTENCE] Fetching Assets for organisation {} status {} category {}", organisationId, status, category);

        List<Bson> filters = new ArrayList<>();
        filters.add(Filters.eq("organisationId", organisationId));
        if (status != null) {
            filters.add(Filters.eq("status", status.name()));
        }
        if (category != null) {
            filters.add(Filters.eq("category", category.name()));
        }

        if (search != null && !search.isBlank()) {
            // Quoted: what somebody types is text to find, never a pattern to run.
            String typed = Pattern.quote(search.strip());
            filters.add(Filters.or(Filters.regex("name", typed, "i"), Filters.regex("serialNumber", typed, "i")));
        }

        return MongoPages.read(getCollection(), Filters.and(filters), NEWEST_FIRST, part, FIELD_AUDIT_TRAIL).map(page -> page.map(AssetPersistenceMapper::toDomain));
    }

    @Override
    public Mono<Void> updateBasicInfo(UUID id, String name, Map<String, String> specifications, AssetAuditEntry auditEntry) {
        log.debug("[PERSISTENCE] Partial Mutation: updateBasicInfo for ID: {}", id);

        Bson update = Updates.combine(
                Updates.set("name", name),
                Updates.set("specifications", new LinkedHashMap<>(specifications)),
                Updates.set(FIELD_UPDATED_AT, Instant.now()),
                Updates.push(FIELD_AUDIT_TRAIL, AuditEntryDocument.fromDomain(auditEntry))
        );

        return executeUpdate(id, auditEntry, update);
    }

    @Override
    public Mono<Void> updateAssignment(UUID id, UUID assignedToUserId, UUID locationId, AssetAuditEntry auditEntry) {
        log.debug("[PERSISTENCE] Partial Mutation: updateAssignment for ID: {}", id);

        Bson update = Updates.combine(
                Updates.set("assignedToUserId", assignedToUserId),
                Updates.set("locationId", locationId),
                Updates.set(FIELD_UPDATED_AT, Instant.now()),
                Updates.push(FIELD_AUDIT_TRAIL, AuditEntryDocument.fromDomain(auditEntry))
        );

        return executeUpdate(id, auditEntry, update);
    }

    @Override
    public Mono<Void> updateStatus(UUID id, AssetStatus status, AssetAuditEntry auditEntry) {
        log.debug("[PERSISTENCE] Partial Mutation: updateStatus for ID: {}", id);

        Bson update = Updates.combine(
                Updates.set("status", status.name()),
                Updates.set(FIELD_UPDATED_AT, Instant.now()),
                Updates.push(FIELD_AUDIT_TRAIL, AuditEntryDocument.fromDomain(auditEntry))
        );

        return executeUpdate(id, auditEntry, update);
    }

    @Override
    public Mono<Boolean> existsByOrganisationIdAndSerialNumber(UUID organisationId, String serialNumber) {
        Bson filter = Filters.and(
                Filters.eq("organisationId", organisationId),
                Filters.eq("serialNumber", serialNumber)
        );

        return Mono.from(getCollection().countDocuments(filter, new com.mongodb.client.model.CountOptions().limit(1)))
                .map(count -> count > 0)
                .defaultIfEmpty(false);
    }

    /**
     * A guarded write (platform race audit): only if the asset still has the status the caller read, which is the {@code fromStatus} of the audit entry.
     * No match is a 404 when the asset does not exist and a conflict when it does (someone else changed it since it was read).
     */
    private Mono<Void> executeUpdate(UUID id, AssetAuditEntry auditEntry, Bson update) {
        Bson filter = Filters.and(Filters.eq(FIELD_ID, id), Filters.eq("status", auditEntry.fromStatus().name()));
        return Mono.from(getCollection().updateOne(filter, update))
                .flatMap(result -> {
                    if (result.getMatchedCount() > 0) {
                        return Mono.<Void>empty();
                    }
                    return Mono.from(getCollection().countDocuments(Filters.eq(FIELD_ID, id)))
                            .flatMap(count -> count == 0
                                    ? Mono.<Void>error(new AssetNotFoundException(id))
                                    : Mono.<Void>error(new InvalidAssetStatusException(
                                            "The asset was changed by someone else while this change was being recorded; read it again and retry.")));
                });
    }
}
