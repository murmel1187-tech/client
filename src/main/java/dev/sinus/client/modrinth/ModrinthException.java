package dev.sinus.client.modrinth;

public class ModrinthException extends RuntimeException {
    public ModrinthException(String message) {
        super(message);
    }

    public ModrinthException(String message, Throwable cause) {
        super(message, cause);
    }
}
