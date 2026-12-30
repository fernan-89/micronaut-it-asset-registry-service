package com.thinklab.infrastructure.adapter.out.persistence.repository;

import com.mongodb.client.model.IndexModel;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.thinklab.kit.data.DeclaredIndexes;
import jakarta.inject.Singleton;

import java.util.List;

/**
 * The indexes of the collection, which the kit creates at startup (kit ADR-012). The unique one is what refuses a repeated serial number
 * when two requests arrive together.
 */
@Singleton
public class AssetIndexes implements DeclaredIndexes {

    static final String SERIAL_NUMBER = "organisationId_1_serialNumber_1";

    @Override
    public String collection() {
        return AssetMongoRepositoryAdapter.COLLECTION_NAME;
    }

    @Override
    public List<IndexModel> indexes() {
        return List.of(
                new IndexModel(Indexes.ascending("organisationId", "serialNumber"), new IndexOptions().name(SERIAL_NUMBER).unique(true)),
                AssetMongoRepositoryAdapter.NEWEST_FIRST.index("organisationId"));
    }
}
