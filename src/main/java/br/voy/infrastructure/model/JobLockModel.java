package br.voy.infrastructure.model;

import java.time.LocalDateTime;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "job_lock", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobLockModel {

    @Id private String lockName;

    private LocalDateTime lockedUntil;
    private String owner;
}
