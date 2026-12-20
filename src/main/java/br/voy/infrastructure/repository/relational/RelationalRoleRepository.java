package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.RoleName;
import br.voy.domain.repository.RoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RelationalRoleRepository implements RoleRepository {

    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void assign(Long userId, RoleName role) {
        Long roleId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.role WHERE name = ?", Long.class, role.name());
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                userId,
                roleId);
    }

    @Override
    public boolean hasRole(Long userId, RoleName role) {
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.user_role ur "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "WHERE ur.user_id = ? AND r.name = ?",
                        Integer.class,
                        userId,
                        role.name());
        return count != null && count > 0;
    }

    @Override
    public long countUsers(RoleName role) {
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.user_role ur "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "WHERE r.name = ?",
                        Long.class,
                        role.name());
        return count == null ? 0L : count;
    }
}
