package ru.sut.malldocs.view;

import ru.sut.malldocs.model.User;

public record UserView(long id, String login, String fullName, String role, Long tenantId, boolean blocked, int version, String createdAt) {
    public static UserView fromModel(User u) {
        return new UserView(
                u.getId(),
                u.getLogin(),
                u.getFullName(),
                u.getRole().name(),
                u.getTenantId(),
                u.isBlocked(),
                u.getVersion(),
                u.getCreatedAt()
        );
    }
}