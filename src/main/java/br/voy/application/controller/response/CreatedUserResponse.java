package br.voy.application.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Schema(name = "CreatedUserResponse", description = "Id of a user created by an admin")
public class CreatedUserResponse {

    @Schema(description = "User id", example = "12")
    private Long id;
}
