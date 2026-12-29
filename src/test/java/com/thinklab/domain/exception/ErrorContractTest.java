package com.thinklab.domain.exception;

import com.thinklab.infrastructure.adapter.in.web.handler.ViolationsProblemExtension;
import com.thinklab.kit.web.GlobalExceptionHandler;
import io.micronaut.http.HttpHeaders;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorContractTest {

    private GlobalExceptionHandler exceptionHandler;
    private HttpRequest<?> request;
    private HttpHeaders headers;

    @BeforeEach
    void setUp() {
        exceptionHandler = new GlobalExceptionHandler(List.of(new ViolationsProblemExtension()));
        request = Mockito.mock(HttpRequest.class);
        headers = Mockito.mock(HttpHeaders.class);
        Mockito.when(request.getPath()).thenReturn("/it-asset-registry/v1/test");
        Mockito.when(request.getAttribute(Mockito.eq("traceId"), Mockito.eq(String.class))).thenReturn(Optional.empty());
        Mockito.when(request.getHeaders()).thenReturn(headers);
        Mockito.when(headers.get("X-Trace-Id")).thenReturn(null);
    }

    private Map<String, Object> assertProblem(HttpResponse<Map<String, Object>> response, HttpStatus status, String code) {
        assertNotNull(response);
        assertEquals(status, response.getStatus());
        Map<String, Object> body = response.body();
        assertNotNull(body);
        assertEquals(status.getCode(), body.get("status"));
        assertEquals(code, body.get("error_code"));
        assertEquals("/it-asset-registry/v1/test", body.get("instance"));
        assertNotNull(body.get("timestamp"));
        assertNotNull(body.get("title"));
        assertNotNull(body.get("type"));
        return body;
    }

    @Test
    @DisplayName("AssetNotFoundException maps to 404 with ERR-AST-00404")
    void notFound() {
        UUID id = UUID.randomUUID();

        Map<String, Object> body = assertProblem(exceptionHandler.handle(request, new AssetNotFoundException(id)),
                HttpStatus.NOT_FOUND, "ERR-AST-00404");

        assertTrue(body.get("detail").toString().contains(id.toString()));
        assertEquals("https://api.thinklab.com/errors/err-ast-00404", body.get("type"));
    }

    @Test
    @DisplayName("DuplicateAssetException maps to 409 with ERR-AST-00409")
    void conflict() {
        assertProblem(exceptionHandler.handle(request, new DuplicateAssetException("dup")), HttpStatus.CONFLICT, "ERR-AST-00409");
    }

    @Test
    @DisplayName("InvalidAssetStatusException maps to 409 Conflict with ERR-AST-00409 (AST-03)")
    void stateConflictIs409() {
        Map<String, Object> body = assertProblem(exceptionHandler.handle(request, new InvalidAssetStatusException("Illegal transition")),
                HttpStatus.CONFLICT, "ERR-AST-00409");

        assertEquals("Illegal transition", body.get("detail"));
    }

    @Test
    @DisplayName("SpecificationValidationException maps to 422 with ERR-AST-00422 and carries the violations list")
    void specificationValidation() {
        Map<String, Object> body = assertProblem(
                exceptionHandler.handle(request, new SpecificationValidationException("Schema violated", java.util.List.of("$.cpu: is missing"))),
                HttpStatus.UNPROCESSABLE_ENTITY, "ERR-AST-00422");

        assertEquals(java.util.List.of("$.cpu: is missing"), body.get("violations"));
    }

    @Test
    @DisplayName("CiTypeCatalogUnavailableException maps to 503 with ERR-AST-00503")
    void catalogUnavailable() {
        assertProblem(exceptionHandler.handle(request, new com.thinklab.domain.exception.CiTypeCatalogUnavailableException("catalog down", new RuntimeException("x"))),
                HttpStatus.SERVICE_UNAVAILABLE, "ERR-AST-00503");
    }

    @Test
    @DisplayName("AssetNotFoundException also accepts a message of its own")
    void withItsOwnMessage() {
        assertProblem(exceptionHandler.handle(request, new AssetNotFoundException("x")), HttpStatus.NOT_FOUND, "ERR-AST-00404");
    }
}
