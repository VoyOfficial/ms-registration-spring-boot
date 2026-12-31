package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.RoleName;
import br.voy.domain.repository.RoleRepository;
import java.util.List;
import java.util.Optional;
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

    @Override
    public Optional<Long> findSingleUserId(RoleName role) {
        List<Long> ids =
                jdbcTemplate.query(
                        "SELECT ur.user_id FROM registration.user_role ur "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "WHERE r.name = ?",
                        (rows, index) -> rows.getLong(1),
                        role.name());
        if (ids.size() != 1) {
            return Optional.empty();
        }
        return Optional.of(ids.get(0));
    }
}
