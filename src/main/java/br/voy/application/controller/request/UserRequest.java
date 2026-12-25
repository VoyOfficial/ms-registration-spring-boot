package br.voy.application.controller.request;

import br.voy.application.validation.cpfAlreadyExists.CpfAlreadyExist;
import br.voy.application.validation.strongPassword.StrongPassword;
import br.voy.application.validation.valueOfEnum.ValueOfEnum;
import br.voy.domain.entity.User;
import br.voy.domain.entity.enums.MaritalStatusEnum;
import br.voy.domain.entity.enums.SexEnum;
import br.voy.domain.utils.EmailNormalizer;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.Locale;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Null;
import javax.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.validator.constraints.br.CPF;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "UserRequest", description = "Payload to register a new user")
public class UserRequest extends AbstractRequest {

    @Schema(description = "First name", example = "Axel")
    @Size(min = 3, max = 30)
    private String name;

    @Schema(description = "Last name", example = "Rose")
    @Size(min = 3, max = 50)
    private String surname;

    @Schema(description = "Phone in E.164-like format", example = "+5511938213160")
    @Size(min = 11, max = 14)
    private String phone;

    @JsonFormat(pattern = "yyyy-MM-dd", shape = JsonFormat.Shape.STRING)
    @Schema(description = "Date of birth", example = "1990-05-20", type = "string", format = "date")
    private LocalDate dateBirth;

    @Schema(
            description = "Civil status accepted by the registry API",
            example = "SINGLE",
            allowableValues = {"SINGLE", "MARRIED", "DIVORCED", "SEPARATED", "WIDOWED"})
    @ValueOfEnum(
            enumClass = MaritalStatusEnum.class,
            message = "{user.marital.status.message.invalid}")
    private String maritalStatus;

    @Schema(
            description = "Biological sex option selected at signup",
            example = "MALE",
            allowableValues = {"MALE", "FEMALE", "DO_NOT_INFORM"})
    @ValueOfEnum(enumClass = SexEnum.class, message = "{user.sex.message.invalid}")
    private String sex;

    @Schema(description = "City", example = "Lafayette")
    @Size(max = 30)
    private String city;

    @Schema(description = "State UF / code", example = "IN")
    @Size(max = 2)
    private String state;

    @Schema(description = "CPF", example = "09776012850")
    @CPF
    @CpfAlreadyExist(message = "{user.cpf.field.message.already.exists}")
    private String cpf;

    @Schema(description = "Occupation", example = "Vocalist")
    @Size(max = 30)
    private String occupation;

    @Schema(description = "Login email", example = "ada@voy.test")
    @NotBlank
    @Email
    private String email;

    @Schema(
            description =
                    "Login password. Never returned. At least 8 characters, at most 72 bytes, with 1 uppercase letter, 1 lowercase letter, 1 digit and 1 special character.",
            example = "Secret1!")
    @NotBlank
    @StrongPassword
    private String password;

    @Null
    @Schema(description = "Rejected. Signup cannot choose a role.")
    private Object role;

    @Null
    @Schema(description = "Rejected. Signup cannot choose roles.")
    private Object roles;

    @Override
    public User toDomain() {

        return User.builder()
                .id(null)
                .name(blankToNull(name))
                .surname(blankToNull(surname))
                .phone(blankToNull(phone))
                .dateBirth(dateBirth)
                .maritalStatus(enumOrNull(maritalStatus, MaritalStatusEnum.class))
                .sex(enumOrNull(sex, SexEnum.class))
                .city(blankToNull(city))
                .state(blankToNull(state))
                .cpf(blankToNull(cpf))
                .occupation(blankToNull(occupation))
                .email(email == null ? null : EmailNormalizer.normalize(email))
                .password(password)
                .build();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    private static <E extends Enum<E>> E enumOrNull(String value, Class<E> type) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
    }
}
