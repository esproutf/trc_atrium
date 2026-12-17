package ru.sut.malldocs.util;

public interface ServerEventListener {
    ServerEventListener NOOP = new ServerEventListener() {};

    default void onInfo(String component, String message) {
    }

    default void onWarn(String component, String message) {
    }

    default void onError(String component, String message, Throwable throwable) {
    }
}