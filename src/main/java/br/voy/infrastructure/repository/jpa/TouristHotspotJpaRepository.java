package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.TouristHotspotModel;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TouristHotspotJpaRepository extends JpaRepository<TouristHotspotModel, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            "delete from TouristHotspotModel hotspot where hotspot.destinationId = :destinationId"
                    + " and hotspot.source = 'OSM_DERIVED'")
    void deleteOsmDerivedByDestinationId(@Param("destinationId") Long destinationId);

    List<TouristHotspotModel> findByDestinationId(Long destinationId);
}
