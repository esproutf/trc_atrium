package ru.sut.malldocs.service;

import ru.sut.malldocs.dao.AuditLogDao;
import ru.sut.malldocs.model.AuditLog;
import ru.sut.malldocs.model.SessionInfo;
import ru.sut.malldocs.util.ServerEventListener;

import java.sql.SQLException;

public class AuditService {
    private static final int MAX_LOGIN_LEN = 64;
    private static final int MAX_ROLE_LEN = 20;
    private static final int MAX_ACTION_LEN = 80;
    private static final int MAX_ENTITY_TYPE_LEN = 60;
    private static final int MAX_DETAILS_LEN = 500;
    private static final int MAX_IP_LEN = 64;

    private final AuditLogDao auditLogDao;
    private final ServerEventListener listener;

    public AuditService(AuditLogDao auditLogDao) {
        this(auditLogDao, ServerEventListener.NOOP);
    }

    public AuditService(AuditLogDao auditLogDao, ServerEventListener listener) {
        this.auditLogDao = auditLogDao;
        this.listener = listener != null ? listener : ServerEventListener.NOOP;
    }

    public void record(SessionInfo session, String action, String entityType, Long entityId, String details, String ipAddress) {
        AuditLog log = new AuditLog();
        if (session != null) {
            log.setUserId(session.getUserId());
            log.setUserLogin(truncate(session.getLogin(), MAX_LOGIN_LEN));
            log.setUserRole(truncate(session.getRole().name(), MAX_ROLE_LEN));
        } else {
            log.setUserLogin("anonymous");
            log.setUserRole("GUEST");
        }
        log.setAction(truncate(action, MAX_ACTION_LEN));
        log.setEntityType(truncate(entityType, MAX_ENTITY_TYPE_LEN));
        log.setEntityId(entityId);
        log.setDetails(truncate(details, MAX_DETAILS_LEN));
        log.setIpAddress(truncate(ipAddress, MAX_IP_LEN));
        try {
            auditLogDao.append(log);
        } catch (SQLException ex) {
            listener.onWarn("AuditService", "Не удалось записать событие аудита: " + ex.getMessage());
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }
}