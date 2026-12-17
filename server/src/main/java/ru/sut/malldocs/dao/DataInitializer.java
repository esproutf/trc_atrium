package ru.sut.malldocs.dao;

import ru.sut.malldocs.model.Role;
import ru.sut.malldocs.model.Ticket;
import ru.sut.malldocs.model.TicketComment;
import ru.sut.malldocs.model.User;
import ru.sut.malldocs.util.PasswordUtil;
import ru.sut.malldocs.util.ServerEventListener;

import java.sql.SQLException;
import java.util.Optional;

public final class DataInitializer {
    private DataInitializer() {
    }

    public static void ensureDefaultUsers(UserDao userDao) {
        ensureDefaultData(userDao, null, null, ServerEventListener.NOOP);
    }

    public static void ensureDefaultData(UserDao userDao, TenantDao tenantDao, TicketDao ticketDao) {
        ensureDefaultData(userDao, tenantDao, ticketDao, ServerEventListener.NOOP);
    }

    public static void ensureDefaultData(UserDao userDao, TenantDao tenantDao, TicketDao ticketDao, ServerEventListener listener) {
        ServerEventListener log = listener != null ? listener : ServerEventListener.NOOP;
        try {
            ensureUser(userDao, "admin", "admin123", "Администратор Системы", Role.ADMIN, null, log);
            ensureUser(userDao, "staff", "staff123", "Никитенко Виктория Фёдоровна", Role.STAFF, null, log);
            ensureUser(userDao, "engineer_petrov", "staff123", "Петров Сергей Иванович", Role.STAFF, null, log);
            ensureUser(userDao, "manager_ivanova", "staff123", "Иванова Ольга Дмитриевна", Role.STAFF, null, log);

            if (tenantDao == null || tenantDao.findById(1L).isPresent()) {
                ensureUser(userDao, "tenant_fashion", "tenant123", "Лебедева Анна Сергеевна", Role.TENANT, 1L, log);
            }
            if (tenantDao == null || tenantDao.findById(2L).isPresent()) {
                ensureUser(userDao, "tenant_coffee", "tenant123", "Смирнов Игорь Петрович", Role.TENANT, 2L, log);
            }

            if (tenantDao == null || tenantDao.findById(3L).isPresent()) {
                ensureUser(userDao, "tenant_cinema", "tenant123", "Кузнецова Мария Владимировна", Role.TENANT, 3L, log);
            }

            if (tenantDao == null || tenantDao.findById(4L).isPresent()) {
                ensureUser(userDao, "tenant_tech", "tenant123", "Васильев Дмитрий Андреевич", Role.TENANT, 4L, log);
            }

            if (ticketDao != null && tenantDao != null && ticketDao.countAll() == 0) {
                Optional<User> staffOpt = userDao.findByLogin("staff");
                Optional<User> engineerOpt = userDao.findByLogin("engineer_petrov");
                Optional<User> fashionOpt = userDao.findByLogin("tenant_fashion");
                Optional<User> coffeeOpt = userDao.findByLogin("tenant_coffee");
                Optional<User> cinemaOpt = userDao.findByLogin("tenant_cinema");

                if (staffOpt.isPresent() && fashionOpt.isPresent() && tenantDao.findById(1L).isPresent()) {
                    Ticket t1 = new Ticket();
                    t1.setTenantId(1L);
                    t1.setCreatedByUserId(fashionOpt.get().getId());
                    t1.setAssignedStaffId(staffOpt.get().getId());
                    t1.setSubject("Согласование новой витрины");
                    t1.setDescription("Просим согласовать дизайн зимней витрины согласно брендбуку.");
                    t1.setPriority("MEDIUM");
                    t1.setStatus("IN_PROGRESS");
                    Ticket created1 = ticketDao.create(t1);

                    TicketComment c1 = new TicketComment();
                    c1.setTicketId(created1.getId());
                    c1.setAuthorUserId(fashionOpt.get().getId());
                    c1.setAuthorName(fashionOpt.get().getFullName());
                    c1.setAuthorRole(Role.TENANT.name());
                    c1.setMessage("Приложили 3 варианта дизайна в документы.");
                    ticketDao.addComment(c1);
                }

                if (engineerOpt.isPresent() && coffeeOpt.isPresent() && tenantDao.findById(2L).isPresent()) {
                    Ticket t2 = new Ticket();
                    t2.setTenantId(2L);
                    t2.setCreatedByUserId(coffeeOpt.get().getId());
                    t2.setAssignedStaffId(engineerOpt.get().getId());
                    t2.setSubject("Мерцает свет в зале");
                    t2.setDescription("Периодически отключается освещение над барной стойкой.");
                    t2.setPriority("HIGH");
                    t2.setStatus("OPEN");
                    ticketDao.create(t2);
                }

                if (staffOpt.isPresent() && cinemaOpt.isPresent() && tenantDao.findById(3L).isPresent()) {
                    Ticket t3 = new Ticket();
                    t3.setTenantId(3L);
                    t3.setCreatedByUserId(cinemaOpt.get().getId());
                    t3.setAssignedStaffId(staffOpt.get().getId());
                    t3.setSubject("Отчет о выручке за ноябрь");
                    t3.setDescription("Направляем отчет о товарообороте за прошлый месяц.");
                    t3.setPriority("LOW");
                    t3.setStatus("CLOSED");
                    ticketDao.create(t3);
                } 
            }
        } catch (SQLException ex) {
            log.onError("DataInitializer", "Не удалось инициализировать начальные данные", ex);
        }
    }

    private static void ensureUser(UserDao dao, String login, String rawPassword, String fullName, Role role, Long tenantId, ServerEventListener log) throws SQLException {
        if (dao.findByLogin(login).isPresent()) {
            return;
        }
        User u = new User();
        u.setLogin(login);
        u.setPasswordHash(PasswordUtil.hashPassword(rawPassword));
        u.setFullName(fullName);
        u.setRole(role);
        u.setTenantId(tenantId);
        u.setBlocked(false);
        dao.create(u);
        log.onInfo("DataInitializer", "Создан начальный пользователь: " + login);
    }
}