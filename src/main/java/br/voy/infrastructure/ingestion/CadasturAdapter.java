package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.PlaceSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CadasturAdapter extends FileOpenDataAdapter {

    public CadasturAdapter(@Value("${voy.opendata.cadastur.uri:}") String uri) {
        super(PlaceSource.CADASTUR, uri);
    }
}
