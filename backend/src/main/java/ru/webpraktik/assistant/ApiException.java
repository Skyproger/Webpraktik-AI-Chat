package ru.webpraktik.assistant;

/** An error with a predictable JSON body: {"error": {"code": "...", "message": "..."}}. */
public final class ApiException extends RuntimeException {

    public final int status;
    public final String code;

    public ApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static ApiException unauthenticated() {
        return new ApiException(401, "unauthenticated", "Нужен вход в систему.");
    }

    public static ApiException notFound() {
        return new ApiException(404, "not_found", "Не найдено.");
    }
}
