package com.thinklab.infrastructure.adapter.out.persistence.repository;

import com.mongodb.client.model.CountOptions;
import com.mongodb.client.model.Filters;
import com.mongodb.reactivestreams.client.MongoCollection;
import com.thinklab.domain.repository.ProcessedEventRepository;
import com.thinklab.kit.data.MongoFailures;
import com.thinklab.kit.data.ServiceDatabase;
import jakarta.inject.Singleton;
import org.bson.Document;
import reactor.core.publisher.Mono;

import java.util.Date;
import java.util.Objects;

/**
 * {@link ProcessedEventRepository} on MongoDB: one document per handled event, keyed by {@code _id}, so the
 * primary-key index makes both the check and the idempotent insert cheap and race-free.
 */
@Singleton
public class ProcessedEventMongoRepositoryAdapter implements ProcessedEventRepository {

    static final String COLLECTION_NAME = "processed_events";

    private final ServiceDatabase database;

    public ProcessedEventMongoRepositoryAdapter(ServiceDatabase database) {
        this.database = database;
    }

    private MongoCollection<Document> collection() {
        return database.collection(COLLECTION_NAME);
    }

    @Override
    public Mono<Boolean> isProcessed(String eventKey) {
        Objects.requireNonNull(eventKey, "Infrastructure constraint violated: eventKey cannot be null.");
        return Mono.from(collection().countDocuments(Filters.eq("_id", eventKey), new CountOptions().limit(1)))
                .map(count -> count > 0)
                .defaultIfEmpty(false);
    }

    @Override
    public Mono<Void> markProcessed(String eventKey) {
        Objects.requireNonNull(eventKey, "Infrastructure constraint violated: eventKey cannot be null.");
        return Mono.from(collection().insertOne(new Document("_id", eventKey).append("processedAt", new Date())))
                .then()
                .onErrorResume(MongoFailures::isDuplicateKey, e -> Mono.empty());
    }
}
