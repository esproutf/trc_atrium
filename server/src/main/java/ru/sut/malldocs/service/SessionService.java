package ru.sut.malldocs.service;

import ru.sut.malldocs.model.ModelException;
import ru.sut.malldocs.model.SessionInfo;
import ru.sut.malldocs.model.User;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class SessionService {
    private static final Duration DEFAULT_SESSION_TTL = Duration.ofHours(12);
    private final Duration sessionTtl;
    private final Map<String, SessionInfo> sessions = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    public SessionService() {
        this(DEFAULT_SESSION_TTL);
    }

    public SessionService(Duration sessionTtl) {
        this.sessionTtl = sessionTtl;
    }

    public SessionInfo createSession(User user) {
        sessions.entrySet().removeIf(entry -> entry.getValue().isExpired());

        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        SessionInfo session = new SessionInfo(token, user.getId(), user.getLogin(), user.getFullName(), user.getRole(), user.getTenantId(), Instant.now().plus(sessionTtl));
        sessions.put(token, session);
        return session;
    }

    public SessionInfo requireValidSession(String token) throws ModelException {
        if (token == null || token.isBlank()) {
            throw new ModelException(ModelException.Reason.UNAUTHORIZED, "Требуется авторизация: токен сессии отсутствует");
        }
        SessionInfo session = sessions.get(token);
        if (session == null || session.isExpired()) {
            sessions.remove(token);
            throw new ModelException(ModelException.Reason.UNAUTHORIZED, "Сессия истекла или недействительна. Выполните вход повторно");
        }
        return session;
    }

    public void invalidate(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public void invalidateByUserId(long userId) {
        sessions.entrySet().removeIf(entry -> entry.getValue().getUserId() == userId);
    }

    public void invalidateAll() {
        sessions.clear();
    }

    public void invalidateAllExcept(String keepToken) {
        if (keepToken == null || keepToken.isBlank()) {
            sessions.clear();
            return;
        }
        sessions.entrySet().removeIf(entry -> !keepToken.equals(entry.getKey()));
    }
}