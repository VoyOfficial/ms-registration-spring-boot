package br.voy.domain.repository;

public interface CuratorRepository {

    void createActive(Long userId);

    boolean isActive(Long userId);
}
