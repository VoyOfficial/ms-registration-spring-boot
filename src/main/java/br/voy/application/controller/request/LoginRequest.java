package br.voy.application.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Schema(name = "LoginRequest", description = "Email and password login")
public class LoginRequest {

    @Schema(description = "Login email", example = "ada@voy.test")
    @NotBlank
    @Email
    private String email;

    @Schema(description = "Login password", example = "correct horse")
    @NotBlank
    private String password;
}
