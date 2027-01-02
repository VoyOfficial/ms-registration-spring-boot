package br.voy.application.controller;

import br.voy.domain.ports.PasswordHasher;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

abstract class AuthFlowBase {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired ObjectMapper objectMapper;

    @Autowired PasswordHasher passwordHasher;

    private AuthAcceptance flows;

    protected abstract String apiToken();

    @BeforeEach
    void setUpFlows() {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
        flows = new AuthAcceptance(mockMvc, jdbcTemplate, objectMapper, apiToken(), passwordHasher);
    }

    @Test
    void legacyWeakPasswordStillLogsIn() throws Exception {
        flows.legacyWeakPasswordStillLogsIn();
    }

    @Test
    void validLoginReturnsTokenWithClaims() throws Exception {
        flows.validLoginReturnsTokenWithClaims();
    }

    @Test
    void wrongPasswordAndUnknownEmailReturnIdentical401() throws Exception {
        flows.wrongPasswordAndUnknownEmailReturnIdentical401();
    }

    @Test
    void invalidLoginAndSignupBodiesReturn422() throws Exception {
        flows.invalidLoginAndSignupBodiesReturn422();
    }

    @Test
    void unauthenticatedInvalidProtectedBodiesReturn401() throws Exception {
        flows.unauthenticatedInvalidProtectedBodiesReturn401();
    }

    @Test
    void weakPasswordsReturn422WithTheFailedRule() throws Exception {
        flows.weakPasswordsReturn422WithTheFailedRule();
    }

    @Test
    void rejectedTokensReturn401() throws Exception {
        flows.rejectedTokensReturn401();
    }

    @Test
    void curatorPlaceAccessFollowsRoleAndActiveFlag() throws Exception {
        flows.curatorPlaceAccessFollowsRoleAndActiveFlag();
    }

    @Test
    void invalidCuratorPlaceBodiesReturn422() throws Exception {
        flows.invalidCuratorPlaceBodiesReturn422();
    }

    @Test
    void adminCreatesCuratorAtomically() throws Exception {
        flows.adminCreatesCuratorAtomically();
    }

    @Test
    void publicSignupCannotSetRole() throws Exception {
        flows.publicSignupCannotSetRole();
    }

    @Test
    void publicSignupCannotSetRoles() throws Exception {
        flows.publicSignupCannotSetRoles();
    }

    @Test
    void passwordsAreStoredAsBcrypt() throws Exception {
        flows.passwordsAreStoredAsBcrypt();
    }

    @Test
    void personalDataStaysOutOfLogsErrorsAndToken() throws Exception {
        flows.personalDataStaysOutOfLogsErrorsAndToken();
    }

    @Test
    void migrationsStartAtV23WithoutSecrets() throws Exception {
        flows.migrationsStartAtV23WithoutSecrets();
    }
}
