package br.voy.infrastructure.model;

import java.time.LocalDate;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "google_call_usage",
        schema = "registration",
        uniqueConstraints = @UniqueConstraint(columnNames = {"destination_id", "usage_date"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GoogleCallUsageModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "destination_id")
    private Long destinationId;

    @Column(name = "usage_date")
    private LocalDate usageDate;

    private Integer calls;
}
