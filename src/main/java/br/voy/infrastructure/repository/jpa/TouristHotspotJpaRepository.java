package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.TouristHotspotModel;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TouristHotspotJpaRepository extends JpaRepository<TouristHotspotModel, Long> {}
