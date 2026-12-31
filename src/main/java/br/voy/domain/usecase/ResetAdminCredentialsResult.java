package br.voy.domain.usecase;

public enum ResetAdminCredentialsResult {
    NO_ADMIN,
    WEAK_PASSWORD,
    EMAIL_CONFLICT,
    RESET,
    UNCHANGED
}
