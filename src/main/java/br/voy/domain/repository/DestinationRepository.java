package br.voy.domain.repository;

import br.voy.domain.entity.Destination;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DestinationRepository {

    List<Destination> findAll();

    Optional<Destination> findById(Long id);

    Optional<Destination> findBySlug(String slug);

    Destination save(Destination destination);

    int countProvisionedSince(LocalDateTime since);
}
