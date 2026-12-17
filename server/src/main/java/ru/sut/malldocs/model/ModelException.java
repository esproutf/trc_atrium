package ru.sut.malldocs.model;

public class ModelException extends Exception {
    public enum Reason {
        BAD_REQUEST,
        UNAUTHORIZED,
        FORBIDDEN,
        NOT_FOUND,
        CONFLICT,
        OPTIMISTIC_LOCK,
        STORAGE_ERROR,
        DATABASE_ERROR
    }

    private final Reason reason;
    private final String detail;

    public ModelException(Reason reason, String detail) {
        super(detail == null || detail.isBlank() ? reason.name() : detail);
        this.reason = reason;
        this.detail = detail == null ? "" : detail;
    }

    public Reason getReason() {
        return reason;
    }

    public String getDetail() {
        return detail;
    }
}
