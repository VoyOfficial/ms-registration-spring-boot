package br.voy.testsupport;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.web.servlet.ResultActions;

public final class ValidationErrorAssertions {

    private ValidationErrorAssertions() {}

    public static ResultActions expectBlankDecision(ResultActions actions) throws Exception {
        return actions.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("Validation"))
                .andExpect(jsonPath("$.message").value("Validation Error"))
                .andExpect(jsonPath("$.errors.decision").value("must not be blank"));
    }

    public static ResultActions expectBlankDecision(ResultActions actions, String path)
            throws Exception {
        return expectBlankDecision(actions).andExpect(jsonPath("$.path").value(path));
    }
}
