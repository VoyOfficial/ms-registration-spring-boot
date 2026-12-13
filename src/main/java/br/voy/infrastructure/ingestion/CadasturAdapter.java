package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.PlaceSource;
import org.springframework.stereotype.Component;

@Component
public class CadasturAdapter extends FileOpenDataAdapter {

    public CadasturAdapter() {
        super(PlaceSource.CADASTUR, "opendata/cadastur-sample.json");
    }
}
