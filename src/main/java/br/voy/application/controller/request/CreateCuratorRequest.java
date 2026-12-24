package br.voy.application.controller.request;

import br.voy.application.validation.strongPassword.StrongPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Schema(name = "CreateCuratorRequest", description = "Admin creates a curator")
public class CreateCuratorRequest {

    @Schema(description = "Curator name", example = "Ada")
    @NotBlank
    @Size(max = 30)
    private String name;

    @Schema(description = "Login email", example = "ada@voy.test")
    @NotBlank
    @Email
    private String email;

    @Schema(
            description =
                    "Initial password. At least 8 characters, at most 72 bytes, with 1 uppercase letter, 1 lowercase letter, 1 digit and 1 special character.",
            example = "Curator1!")
    @NotBlank
    @StrongPassword
    private String password;
}
