package ru.webpraktik.assistant;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    public static ResponseEntity<Map<String, Object>> body(int status, String code, String message) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", Map.of("code", code, "message", message)));
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> api(ApiException e) {
        return body(e.status, e.code, e.getMessage());
    }

    @ExceptionHandler(Store.IndexUnavailableException.class)
    ResponseEntity<Map<String, Object>> index(Store.IndexUnavailableException e) {
        log.error("index is unavailable: {}", e.getMessage());
        return body(503, "index_unavailable", "Индекс документов недоступен.");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> other(Exception e) {
        if (e instanceof ErrorResponse response) {
            int status = response.getStatusCode().value();
            return switch (status) {
                case 404 -> body(404, "not_found", "Не найдено.");
                case 405 -> body(405, "method_not_allowed", "Метод не поддерживается.");
                default -> status < 500
                        ? body(status, "invalid_request", "Некорректный запрос.")
                        : body(status, "internal_error", "Внутренняя ошибка сервера.");
            };
        }
        log.error("unhandled error", e);
        return body(500, "internal_error", "Внутренняя ошибка сервера.");
    }
}
