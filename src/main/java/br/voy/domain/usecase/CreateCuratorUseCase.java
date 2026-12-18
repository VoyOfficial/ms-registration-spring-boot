package br.voy.domain.usecase;

public interface CreateCuratorUseCase {

    Long create(String name, String email, String password);
}
