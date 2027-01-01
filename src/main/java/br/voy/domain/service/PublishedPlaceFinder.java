package br.voy.domain.service;

import br.voy.domain.entity.Place;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class PublishedPlaceFinder {

    private final OwnBasePlaceMatcher ownBasePlaceMatcher;
    private final PublishedPlaceAddressMatcher publishedPlaceAddressMatcher;

    public PublishedPlaceFinder(OwnBasePlaceMatcher ownBasePlaceMatcher) {
        this(ownBasePlaceMatcher, null);
    }

    @Autowired
    public PublishedPlaceFinder(
            OwnBasePlaceMatcher ownBasePlaceMatcher,
            PublishedPlaceAddressMatcher publishedPlaceAddressMatcher) {
        this.ownBasePlaceMatcher = ownBasePlaceMatcher;
        this.publishedPlaceAddressMatcher = publishedPlaceAddressMatcher;
    }

    public Optional<Place> nameThenAddress(Place incoming) {
        if (incoming == null || ownBasePlaceMatcher == null) {
            return Optional.empty();
        }
        Optional<Place> named = ownBasePlaceMatcher.match(incoming);
        if (named.isPresent()) {
            return named;
        }
        if (publishedPlaceAddressMatcher == null) {
            return Optional.empty();
        }
        return publishedPlaceAddressMatcher.match(incoming);
    }
}
