package br.voy.application.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(name = "LoginResponse", description = "Access token for the authenticated user")
public class LoginResponse {

    @Schema(
            description =
                    "One-hour JWT returned in this body field. Send the same value in request header X-User-Token.")
    private String token;
}
