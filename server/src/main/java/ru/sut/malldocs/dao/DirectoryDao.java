package ru.sut.malldocs.dao;

import ru.sut.malldocs.model.DirectoryItem;
import ru.sut.malldocs.util.OptimisticLockException;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DirectoryDao {
    private final DatabaseManager db;

    public DirectoryDao(DatabaseManager db) {
        this.db = db;
    }

    public List<DirectoryItem> findByType(String dirType) throws SQLException {
        return findByType(dirType, null);
    }

    public List<DirectoryItem> findByType(String dirType, String search) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT id, dir_type, code, name, description, is_active, version FROM directories WHERE 1=1"
        );
        List<Object> params = new ArrayList<>();
        if (dirType != null && !dirType.isBlank() && !"ALL".equalsIgnoreCase(dirType)) {
            sql.append(" AND dir_type = ?");
            params.add(dirType.trim().toUpperCase());
        }
        if (search != null && !search.isBlank()) {
            sql.append(" AND (code LIKE ? OR name LIKE ? OR COALESCE(description, '') LIKE ?)");
            String like = "%" + search.trim() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY dir_type, id");

        List<DirectoryItem> result = new ArrayList<>();
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        }
        return result;
    }

    public Optional<DirectoryItem> findById(long id) throws SQLException {
        String sql = "SELECT id, dir_type, code, name, description, is_active, version FROM directories WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public DirectoryItem create(DirectoryItem item) throws SQLException {
        String sql = "INSERT INTO directories (dir_type, code, name, description, is_active, version) VALUES (?, ?, ?, ?, ?, 1)";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, item.getDirType());
            ps.setString(2, item.getCode());
            ps.setString(3, item.getName());
            ps.setString(4, item.getDescription());
            ps.setBoolean(5, item.isActive());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    item.setId(keys.getLong(1));
                    item.setVersion(1);
                }
            }
            return item;
        }
    }

    public DirectoryItem update(DirectoryItem item) throws SQLException {
        String sql = "UPDATE directories SET name = ?, description = ?, is_active = ?, version = version + 1 WHERE id = ? AND version = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.getName());
            ps.setString(2, item.getDescription());
            ps.setBoolean(3, item.isActive());
            ps.setLong(4, item.getId());
            ps.setInt(5, item.getVersion());
            if (ps.executeUpdate() == 0) {
                throw new OptimisticLockException("DirectoryItem", item.getId());
            }
            item.setVersion(item.getVersion() + 1);
            return item;
        }
    }

    public boolean deleteById(long id) throws SQLException {
        String sql = "DELETE FROM directories WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private DirectoryItem mapRow(ResultSet rs) throws SQLException {
        DirectoryItem d = new DirectoryItem();
        d.setId(rs.getLong("id"));
        d.setDirType(rs.getString("dir_type"));
        d.setCode(rs.getString("code"));
        d.setName(rs.getString("name"));
        d.setDescription(rs.getString("description"));
        d.setActive(rs.getBoolean("is_active"));
        d.setVersion(rs.getInt("version"));
        return d;
    }
}