package br.voy.infrastructure.model;

import br.voy.domain.entity.Curator;
import java.time.LocalDateTime;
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
@Table(name = "curator", schema = "registration")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CuratorModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private boolean active;
    private LocalDateTime createdAt;

    public static CuratorModel fromDomain(Curator curator) {
        return CuratorModel.builder()
                .id(curator.getId())
                .userId(curator.getUserId())
                .active(curator.isActive())
                .createdAt(curator.getCreatedAt())
                .build();
    }

    public Curator toDomain() {
        return Curator.builder().id(id).userId(userId).active(active).createdAt(createdAt).build();
    }
}
