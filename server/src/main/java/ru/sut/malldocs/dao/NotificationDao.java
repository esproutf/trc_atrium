package ru.sut.malldocs.dao;

import ru.sut.malldocs.model.NotificationItem;
import ru.sut.malldocs.model.Role;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class NotificationDao {
    private static final int MAX_TARGET_ROLE_LEN = 20;
    private static final int MAX_NOTIF_TYPE_LEN = 50;
    private static final int MAX_TITLE_LEN = 180;
    private static final int MAX_MESSAGE_LEN = 400;

    private final DatabaseManager db;

    public NotificationDao(DatabaseManager db) {
        this.db = db;
    }

    public NotificationItem create(NotificationItem item) throws SQLException {
        String sql = "INSERT INTO notifications (user_id, target_role, tenant_id, notif_type, title, message, is_read) VALUES (?, ?, ?, ?, ?, ?, FALSE)";
        String targetRole = truncate(item.getTargetRole(), MAX_TARGET_ROLE_LEN);
        String notifType = truncate(item.getNotifType(), MAX_NOTIF_TYPE_LEN);
        String title = truncate(item.getTitle(), MAX_TITLE_LEN);
        String message = truncate(item.getMessage(), MAX_MESSAGE_LEN);
        item.setTargetRole(targetRole);
        item.setNotifType(notifType);
        item.setTitle(title);
        item.setMessage(message);

        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            if (item.getUserId() != null) {
                ps.setLong(1, item.getUserId());
            } else {
                ps.setNull(1, Types.BIGINT);
            }
            if (targetRole != null) {
                ps.setString(2, targetRole);
            } else {
                ps.setNull(2, Types.VARCHAR);
            }
            if (item.getTenantId() != null) {
                ps.setLong(3, item.getTenantId());
            } else {
                ps.setNull(3, Types.BIGINT);
            }
            ps.setString(4, notifType != null ? notifType : "SYSTEM");
            ps.setString(5, title != null ? title : "");
            ps.setString(6, message != null ? message : "");
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    item.setId(keys.getLong(1));
                }
            }
            return item;
        }
    }

    public boolean existsByTypeAndTitle(String notifType, String title, String targetRole) throws SQLException {
        String sql = "SELECT COUNT(*) FROM notifications WHERE notif_type = ? AND title = ? AND target_role = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, truncate(notifType, MAX_NOTIF_TYPE_LEN));
            ps.setString(2, truncate(title, MAX_TITLE_LEN));
            ps.setString(3, truncate(targetRole, MAX_TARGET_ROLE_LEN));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    public List<NotificationItem> findForUser(long userId, Role role, Long tenantId) throws SQLException {
        String sql;
        if (role == Role.TENANT) {
            sql = (tenantId != null)
                    ? "SELECT id, user_id, target_role, tenant_id, notif_type, title, message, is_read, created_at FROM notifications " +
                      "WHERE (user_id = ?) OR (user_id IS NULL AND target_role = 'TENANT' AND (tenant_id IS NULL OR tenant_id = ?)) ORDER BY id DESC LIMIT 50"
                    : "SELECT id, user_id, target_role, tenant_id, notif_type, title, message, is_read, created_at FROM notifications WHERE user_id = ? ORDER BY id DESC LIMIT 50";
        } else if (role == Role.ADMIN) {
            sql = "SELECT id, user_id, target_role, tenant_id, notif_type, title, message, is_read, created_at FROM notifications " +
                  "WHERE (user_id = ?) OR (user_id IS NULL AND target_role IN ('ADMIN', 'STAFF')) ORDER BY id DESC LIMIT 50";
        } else {
            sql = "SELECT id, user_id, target_role, tenant_id, notif_type, title, message, is_read, created_at FROM notifications " +
                  "WHERE (user_id = ?) OR (user_id IS NULL AND target_role = ?) ORDER BY id DESC LIMIT 50";
        }

        List<NotificationItem> list = new ArrayList<>();
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            if (role == Role.TENANT) {
                if (tenantId != null) {
                    ps.setLong(2, tenantId);
                }
            } else if (role != Role.ADMIN) {
                ps.setString(2, role.name());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    NotificationItem n = new NotificationItem();
                    n.setId(rs.getLong("id"));
                    long uid = rs.getLong("user_id");
                    n.setUserId(rs.wasNull() ? null : uid);
                    n.setTargetRole(rs.getString("target_role"));
                    long tid = rs.getLong("tenant_id");
                    n.setTenantId(rs.wasNull() ? null : tid);
                    n.setNotifType(rs.getString("notif_type"));
                    n.setTitle(rs.getString("title"));
                    n.setMessage(rs.getString("message"));
                    n.setRead(rs.getBoolean("is_read"));
                    Timestamp ts = rs.getTimestamp("created_at");
                    n.setCreatedAt(ts != null ? ts.toInstant().toString() : null);
                    list.add(n);
                }
            }
        }
        return list;
    }

    public boolean markRead(long notificationId, long userId, Role role, Long tenantId) throws SQLException {
        String sql;
        if (role == Role.TENANT) {
            sql = (tenantId != null)
                    ? "UPDATE notifications SET is_read = TRUE WHERE id = ? " +
                      "AND ((user_id = ?) OR (user_id IS NULL AND target_role = 'TENANT' AND (tenant_id IS NULL OR tenant_id = ?)))"
                    : "UPDATE notifications SET is_read = TRUE WHERE id = ? AND user_id = ?";
        } else if (role == Role.ADMIN) {
            sql = "UPDATE notifications SET is_read = TRUE WHERE id = ? " +
                  "AND ((user_id = ?) OR (user_id IS NULL AND target_role IN ('ADMIN', 'STAFF')))";
        } else {
            sql = "UPDATE notifications SET is_read = TRUE WHERE id = ? " +
                  "AND ((user_id = ?) OR (user_id IS NULL AND target_role = ?))";
        }

        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, notificationId);
            ps.setLong(2, userId);
            if (role == Role.TENANT) {
                if (tenantId != null) {
                    ps.setLong(3, tenantId);
                }
            } else if (role != Role.ADMIN) {
                ps.setString(3, role.name());
            }
            return ps.executeUpdate() > 0;
        }
    }

    public int markAllRead(long userId, Role role, Long tenantId) throws SQLException {
        String sql;
        if (role == Role.TENANT) {
            sql = (tenantId != null)
                    ? "UPDATE notifications SET is_read = TRUE WHERE is_read = FALSE " +
                      "AND ((user_id = ?) OR (user_id IS NULL AND target_role = 'TENANT' AND (tenant_id IS NULL OR tenant_id = ?)))"
                    : "UPDATE notifications SET is_read = TRUE WHERE is_read = FALSE AND user_id = ?";
        } else if (role == Role.ADMIN) {
            sql = "UPDATE notifications SET is_read = TRUE WHERE is_read = FALSE " +
                  "AND ((user_id = ?) OR (user_id IS NULL AND target_role IN ('ADMIN', 'STAFF')))";
        } else {
            sql = "UPDATE notifications SET is_read = TRUE WHERE is_read = FALSE " +
                  "AND ((user_id = ?) OR (user_id IS NULL AND target_role = ?))";
        }

        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            if (role == Role.TENANT) {
                if (tenantId != null) {
                    ps.setLong(2, tenantId);
                }
            } else if (role != Role.ADMIN) {
                ps.setString(2, role.name());
            }
            return ps.executeUpdate();
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }
}