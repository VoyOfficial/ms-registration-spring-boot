package br.voy.application.controller;

import static br.voy.testsupport.ValidationErrorAssertions.expectBlankDecision;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class DedupResolveValidationHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Blank dedup decision returns 422")
    void dedupResolveBlankDecisionReturns422() throws Exception {
        Long adminId = insertAdminUser("Admin Blank", "54000000000801", "10987654301");
        Long candidateId = insertPendingDedupCandidate("Blank A", "Blank B");
        for (String body : new String[] {"{}", "{\"decision\":\"\"}", "{\"decision\":\" \"}"}) {
            expectBlankDecision(
                    mockMvc.perform(
                            post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                    .header("X-User-Token", jwt(adminId))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body)));
        }
    }

    @Test
    @DisplayName("Issue reproduction without user token returns 422")
    void dedupResolveIssueReproductionReturns422() throws Exception {
        expectBlankDecision(
                mockMvc.perform(
                        post("/api/registration/v1/admin/places/dedup/999999999/resolve")
                                .contextPath("/api/registration")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")),
                "/api/registration/v1/admin/places/dedup/999999999/resolve");
    }

    @Test
    @DisplayName("Unknown dedup decision returns 422")
    void dedupResolveUnknownDecisionReturns422() throws Exception {
        Long adminId = insertAdminUser("Admin Unknown", "54000000000802", "10987654302");
        Long candidateId = insertPendingDedupCandidate("Unknown A", "Unknown B");
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"NOPE\"}"))
                .andExpect(status().is(HttpStatus.UNPROCESSABLE_ENTITY.value()))
                .andExpect(
                        jsonPath("$.message")
                                .value("Dedup decision must be MERGE or KEEP_SEPARATE"));
    }

    @Test
    @DisplayName("Unknown dedup candidate returns 404")
    void dedupResolveUnknownCandidateReturns404() throws Exception {
        Long adminId = insertAdminUser("Admin Missing", "54000000000803", "10987654303");
        mockMvc.perform(
                        post("/v1/admin/places/dedup/999999999/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().is(HttpStatus.NOT_FOUND.value()))
                .andExpect(jsonPath("$.message").value("Dedup candidate was not found"));
    }
}
