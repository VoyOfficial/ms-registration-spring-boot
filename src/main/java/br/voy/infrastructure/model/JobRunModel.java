package br.voy.infrastructure.model;

import java.time.LocalDateTime;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "job_run", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobRunModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String jobName;
    private String trigger;
    private String status;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private Integer createdCount;

    @Column(length = 500)
    private String errorMessage;
}
