package br.voy.domain.entity;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class Curator {

    private final Long id;
    private final Long userId;
    private final boolean active;
    private final LocalDateTime createdAt;
}
