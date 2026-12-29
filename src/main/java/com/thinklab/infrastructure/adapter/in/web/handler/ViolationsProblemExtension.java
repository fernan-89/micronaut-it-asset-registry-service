package com.thinklab.infrastructure.adapter.in.web.handler;

import com.thinklab.domain.exception.SpecificationValidationException;
import com.thinklab.kit.domain.BusinessException;
import com.thinklab.kit.web.ProblemExtension;
import jakarta.inject.Singleton;

import java.util.Map;

/** Adds the schema violations of a specification (ADR-027) to the problem document, as the {@code violations} member. */
@Singleton
public class ViolationsProblemExtension implements ProblemExtension {

    @Override
    public Map<String, Object> membersFor(BusinessException exception) {
        return exception instanceof SpecificationValidationException invalid ? Map.of("violations", invalid.getViolations()) : Map.of();
    }
}
