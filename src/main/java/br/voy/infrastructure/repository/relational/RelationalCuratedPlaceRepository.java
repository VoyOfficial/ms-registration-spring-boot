package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.Place;
import br.voy.domain.repository.CuratedPlaceRepository;
import br.voy.infrastructure.model.PlaceModel;
import br.voy.infrastructure.repository.jpa.PlaceJpaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RelationalCuratedPlaceRepository implements CuratedPlaceRepository {

    @Autowired private PlaceJpaRepository placeJpaRepository;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public Place save(
            String name,
            double latitude,
            double longitude,
            Long userId,
            String verdict,
            String note) {
        PlaceModel saved =
                placeJpaRepository.save(
                        PlaceModel.builder()
                                .name(name)
                                .latitude(latitude)
                                .longitude(longitude)
                                .address("n/a")
                                .build());
        Long curatorId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.curator WHERE user_id = ?",
                        Long.class,
                        userId);
        jdbcTemplate.update(
                "INSERT INTO registration.place_curation (place_id, curator_id, verdict, note) VALUES (?, ?, ?, ?)",
                saved.getId(),
                curatorId,
                verdict,
                note);
        return saved.toDomain();
    }
}
