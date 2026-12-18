package br.voy.domain.entity;

import br.voy.domain.entity.enums.MaritalStatusEnum;
import br.voy.domain.entity.enums.SexEnum;
import java.time.LocalDate;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@Builder
@EqualsAndHashCode
public class User {

    private Long id;
    private String name;
    private String surname;
    private String phone;
    private LocalDate dateBirth;
    private MaritalStatusEnum maritalStatus;
    private SexEnum sex;
    private String city;
    private String state;
    private String cpf;
    private String occupation;
    private String email;

    /** Raw password. Never persisted and never part of equality. */
    @EqualsAndHashCode.Exclude private String password;

    /** bcrypt hash. Never part of equality so a round-trip without the hash still matches. */
    @EqualsAndHashCode.Exclude private String passwordHash;
}
