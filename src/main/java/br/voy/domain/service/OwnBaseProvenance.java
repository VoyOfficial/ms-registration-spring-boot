package br.voy.domain.service;

import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class OwnBaseProvenance {

    public boolean ownBase(Place place, List<PlaceSourceLink> links) {
        if (place == null) {
            return false;
        }
        if (place.isLocal() || place.isOwnBase()) {
            return true;
        }
        if (ownOrigin(place.getOrigin())) {
            return true;
        }
        if (links == null) {
            return false;
        }
        for (PlaceSourceLink link : links) {
            if (link != null && ownSource(link.getSource())) {
                return true;
            }
        }
        return false;
    }

    public static boolean ownOrigin(PlaceOrigin origin) {
        return origin == PlaceOrigin.OSM
                || origin == PlaceOrigin.FSQ_OS
                || origin == PlaceOrigin.CADASTUR
                || origin == PlaceOrigin.CURATOR;
    }

    public static boolean ownSource(PlaceSource source) {
        return source == PlaceSource.OSM
                || source == PlaceSource.FSQ_OS
                || source == PlaceSource.CADASTUR
                || source == PlaceSource.CURATOR;
    }
}
