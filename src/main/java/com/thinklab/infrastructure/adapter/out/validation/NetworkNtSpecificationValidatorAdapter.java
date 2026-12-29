package com.thinklab.infrastructure.adapter.out.validation;

import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.path.PathType;
import com.thinklab.domain.port.SpecificationValidatorPort;
import jakarta.inject.Singleton;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

/**
 * Validates an Asset's {@code specifications} map against a JSON Schema document fetched from
 * {@code ci-type-catalog-service}, using {@code networknt/json-schema-validator} (this service's own
 * copy of the same library that service uses to syntax-check authored schemas - ADR-027, ADR-031 of
 * {@code ci-type-catalog-service}).
 */
@Singleton
public class NetworkNtSpecificationValidatorAdapter implements SpecificationValidatorPort {

    // LEGACY writes the place of a violation the way the callers have always read it: "$.cpu".
    private final SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().pathType(PathType.LEGACY).build()));
    private final JsonMapper jsonMapper = new JsonMapper();

    @Override
    public List<String> validate(String jsonSchema, Map<String, String> specifications) {
        Schema schema = registry.getSchema(jsonSchema);
        JsonNode payloadNode = jsonMapper.valueToTree(specifications);

        // The message alone does not say which field it is about, so the place goes before it.
        return schema.validate(payloadNode).stream()
                .map(violation -> violation.getInstanceLocation() + ": " + violation.getMessage())
                .distinct()
                .sorted()
                .toList();
    }
}
