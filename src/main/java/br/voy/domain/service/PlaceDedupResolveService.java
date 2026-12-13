package br.voy.domain.service;

import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.exception.DedupAlreadyResolvedException;
import br.voy.domain.exception.DedupCandidateNotFoundException;
import br.voy.domain.exception.DedupDecisionInvalidException;
import br.voy.domain.repository.DedupCandidateRepository;
import br.voy.domain.repository.PlaceRepository;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.domain.usecase.PlaceDedupResolveUseCase;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlaceDedupResolveService implements PlaceDedupResolveUseCase {

    private final DedupCandidateRepository dedupCandidateRepository;
    private final PlaceRepository placeRepository;
    private final PlaceSourceLinkRepository linkRepository;
    private final EntityResolutionService entityResolutionService;

    @Autowired
    public PlaceDedupResolveService(
            DedupCandidateRepository dedupCandidateRepository,
            PlaceRepository placeRepository,
            PlaceSourceLinkRepository linkRepository,
            EntityResolutionService entityResolutionService) {
        this.dedupCandidateRepository = dedupCandidateRepository;
        this.placeRepository = placeRepository;
        this.linkRepository = linkRepository;
        this.entityResolutionService = entityResolutionService;
    }

    @Override
    @Transactional
    public DedupCandidate resolve(Long candidateId, String decision, Long adminUserId) {
        DedupCandidate candidate =
                dedupCandidateRepository
                        .findById(candidateId)
                        .orElseThrow(DedupCandidateNotFoundException::new);
        if (candidate.getState() != DedupState.PENDING_REVIEW) {
            throw new DedupAlreadyResolvedException();
        }
        Place left =
                placeRepository
                        .findPlaceById(candidate.getPlaceAId())
                        .orElseThrow(DedupCandidateNotFoundException::new);
        Place right =
                placeRepository
                        .findPlaceById(candidate.getPlaceBId())
                        .orElseThrow(DedupCandidateNotFoundException::new);
        DedupState state;
        if ("MERGE".equals(decision)) {
            List<PlaceSourceLink> links =
                    linkRepository.findByPlaceIds(List.of(left.getId(), right.getId()));
            var merged = entityResolutionService.merge(left, right, links);
            placeRepository.savePlace(merged.getSurvivor());
            placeRepository.savePlace(merged.getMerged());
            for (PlaceSourceLink link : merged.getLinks()) {
                linkRepository.save(link);
            }
            state = DedupState.MERGED;
        } else if ("KEEP_SEPARATE".equals(decision)) {
            placeRepository.savePlace(
                    left.toBuilder().visibility(PlaceVisibility.PUBLISHED).build());
            placeRepository.savePlace(
                    right.toBuilder().visibility(PlaceVisibility.PUBLISHED).build());
            state = DedupState.KEPT_SEPARATE;
        } else {
            throw new DedupDecisionInvalidException();
        }
        return dedupCandidateRepository.save(
                candidate.toBuilder()
                        .state(state)
                        .resolvedBy(adminUserId)
                        .resolvedAt(LocalDateTime.now())
                        .build());
    }
}
