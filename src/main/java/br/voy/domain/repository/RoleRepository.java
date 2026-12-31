package br.voy.domain.repository;

import br.voy.domain.entity.RoleName;
import java.util.Optional;

public interface RoleRepository {

    void assign(Long userId, RoleName role);

    boolean hasRole(Long userId, RoleName role);

    long countUsers(RoleName role);

    Optional<Long> findSingleUserId(RoleName role);
}
