package br.voy.infrastructure.repository.relational;

import br.voy.domain.repository.CuratorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RelationalCuratorRepository implements CuratorRepository {

    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void createActive(Long userId) {
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
    }

    @Override
    public boolean isActive(Long userId) {
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.curator WHERE user_id = ? AND active = TRUE",
                        Integer.class,
                        userId);
        return count != null && count > 0;
    }
}
