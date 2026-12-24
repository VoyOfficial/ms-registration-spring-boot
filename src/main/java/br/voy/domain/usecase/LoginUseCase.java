package br.voy.domain.usecase;

public interface LoginUseCase {

    String login(String email, String password, String clientIp);
}
