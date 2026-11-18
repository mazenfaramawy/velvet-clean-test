package com.werkhaus.velvet.common.feign;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import feign.Response;
import feign.codec.ErrorDecoder;
import java.io.InputStream;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns a downstream error response into an exception the caller understands.
 * <ul>
 *   <li>4xx with our {@code ApiError} body: rethrown with the <i>same</i> code (a BR-12 from
 *       guest-service stays a BR-12), so the client sees the real reason.</li>
 *   <li>5xx / unreadable: {@link ErrorCode#SERVICE_UNAVAILABLE} (503), nothing saved.</li>
 * </ul>
 */
public class ApiErrorFeignDecoder implements ErrorDecoder {

    private final ObjectMapper objectMapper;

    public ApiErrorFeignDecoder(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        String service = response.request() == null ? methodKey : response.request().url();
        if (response.status() >= 500 || response.status() < 400) {
            return ApiException.serviceUnavailable(serviceName(methodKey), null);
        }
        try (InputStream body = response.body() == null ? null : response.body().asInputStream()) {
            if (body != null) {
                JsonNode node = objectMapper.readTree(body);
                ErrorCode code = byCode(node.path("code").asText());
                if (code != null) {
                    Map<String, Object> errors = new LinkedHashMap<>();
                    node.path("errors").fields().forEachRemaining(e -> errors.put(e.getKey(), e.getValue().asText()));
                    return new ApiException(code, node.path("message").asText(null), errors);
                }
            }
        } catch (Exception ignored) {
            // fall through to a status-based mapping
        }
        return switch (response.status()) {
            case 401 -> new ApiException(ErrorCode.UNAUTHORIZED);
            case 403 -> new ApiException(ErrorCode.FORBIDDEN);
            case 404 -> new ApiException(ErrorCode.NOT_FOUND, "Not found in " + service);
            case 409 -> new ApiException(ErrorCode.CONFLICT);
            default -> new ApiException(ErrorCode.BAD_REQUEST);
        };
    }

    private static ErrorCode byCode(String code) {
        return Arrays.stream(ErrorCode.values()).filter(c -> c.code().equals(code)).findFirst().orElse(null);
    }

    /** "GuestClient#findOrCreate(...)" → "GuestClient" (shown to clients in errors.service). */
    private static String serviceName(String methodKey) {
        int hash = methodKey.indexOf('#');
        return hash > 0 ? methodKey.substring(0, hash) : methodKey;
    }
}
