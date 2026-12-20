package br.voy.domain.repository;

import br.voy.domain.entity.RoleName;

public interface RoleRepository {

    void assign(Long userId, RoleName role);

    boolean hasRole(Long userId, RoleName role);

    long countUsers(RoleName role);
}
