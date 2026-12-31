package br.voy.domain.usecase;

public interface ResetAdminCredentialsUseCase {

    ResetAdminCredentialsResult reset(String email, String rawPassword);
}
