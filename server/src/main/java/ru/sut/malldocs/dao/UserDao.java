package ru.sut.malldocs.dao;

import ru.sut.malldocs.model.Role;
import ru.sut.malldocs.model.User;
import ru.sut.malldocs.util.OptimisticLockException;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserDao {
    private static final String BASE_SELECT =
            "SELECT u.id, u.login, u.password_hash, u.full_name, u.role, u.tenant_id, " +
            "t.organization_name AS tenant_name, u.blocked, u.version, u.created_at " +
            "FROM users u LEFT JOIN tenants t ON t.id = u.tenant_id";

    private final DatabaseManager db;

    public UserDao(DatabaseManager db) {
        this.db = db;
    }

    public Optional<User> findByLogin(String login) throws SQLException {
        String sql = BASE_SELECT + " WHERE u.login = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, login);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        }
    }

    public Optional<User> findById(long id) throws SQLException {
        String sql = BASE_SELECT + " WHERE u.id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        }
    }

    public List<User> findAll() throws SQLException {
        return findAll(null, null);
    }

    public List<User> findAll(String role, String search) throws SQLException {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (role != null && !role.isBlank() && !"ALL".equalsIgnoreCase(role)) {
            sql.append(" AND u.role = ?");
            params.add(role.trim().toUpperCase());
        }
        if (search != null && !search.isBlank()) {
            sql.append(" AND (u.login LIKE ? OR u.full_name LIKE ? OR COALESCE(t.organization_name, '') LIKE ?)");
            String like = "%" + search.trim() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY u.id ASC");

        List<User> list = new ArrayList<>();
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public long countAll() throws SQLException {
        String sql = "SELECT COUNT(*) FROM users";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    public User create(User user) throws SQLException {
        String sql = "INSERT INTO users (login, password_hash, full_name, role, tenant_id, blocked, version) VALUES (?, ?, ?, ?, ?, ?, 1)";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getLogin());
            ps.setString(2, user.getPasswordHash());
            ps.setString(3, user.getFullName());
            ps.setString(4, user.getRole().name());
            if (user.getTenantId() != null) {
                ps.setLong(5, user.getTenantId());
            } else {
                ps.setNull(5, Types.BIGINT);
            }
            ps.setBoolean(6, user.isBlocked());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    user.setId(keys.getLong(1));
                    user.setVersion(1);
                }
            }
        }
        return findById(user.getId()).orElse(user);
    }

    public User update(User user, boolean updatePassword) throws SQLException {
        String sql = updatePassword
                ? "UPDATE users SET full_name = ?, role = ?, tenant_id = ?, blocked = ?, password_hash = ?, version = version + 1 WHERE id = ? AND version = ?"
                : "UPDATE users SET full_name = ?, role = ?, tenant_id = ?, blocked = ?, version = version + 1 WHERE id = ? AND version = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            int idx = 1;
            ps.setString(idx++, user.getFullName());
            ps.setString(idx++, user.getRole().name());
            if (user.getTenantId() != null) {
                ps.setLong(idx++, user.getTenantId());
            } else {
                ps.setNull(idx++, Types.BIGINT);
            }
            ps.setBoolean(idx++, user.isBlocked());
            if (updatePassword) {
                ps.setString(idx++, user.getPasswordHash());
            }
            ps.setLong(idx++, user.getId());
            ps.setInt(idx, user.getVersion());

            int affected = ps.executeUpdate();
            if (affected == 0) {
                throw new OptimisticLockException("User", user.getId());
            }
            user.setVersion(user.getVersion() + 1);
        }
        return findById(user.getId()).orElse(user);
    }

    public void updatePassword(long userId, String newPasswordHash, int version) throws SQLException {
        String sql = "UPDATE users SET password_hash = ?, version = version + 1 WHERE id = ? AND version = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPasswordHash);
            ps.setLong(2, userId);
            ps.setInt(3, version);
            if (ps.executeUpdate() == 0) {
                throw new OptimisticLockException("User", userId);
            }
        }
    }

    public boolean deleteById(long id) throws SQLException {
        String sql = "DELETE FROM users WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private User mapRow(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setLogin(rs.getString("login"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setFullName(rs.getString("full_name"));
        u.setRole(Role.fromString(rs.getString("role")));
        long tenantId = rs.getLong("tenant_id");
        u.setTenantId(rs.wasNull() ? null : tenantId);
        u.setTenantName(rs.getString("tenant_name"));
        u.setBlocked(rs.getBoolean("blocked"));
        u.setVersion(rs.getInt("version"));
        Timestamp ts = rs.getTimestamp("created_at");
        u.setCreatedAt(ts != null ? ts.toInstant().toString() : null);
        return u;
    }
}