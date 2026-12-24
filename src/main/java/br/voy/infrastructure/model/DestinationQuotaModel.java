package br.voy.infrastructure.model;

import java.math.BigDecimal;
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
@Table(name = "destination_quota", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DestinationQuotaModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long destinationId;
    private Integer dailyGoogleCalls;
    private BigDecimal peakMultiplier;
}
