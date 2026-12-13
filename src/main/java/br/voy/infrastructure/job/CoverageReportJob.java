package br.voy.infrastructure.job;

import br.voy.domain.service.CoverageReportService;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("job")
public class CoverageReportJob {

    private final CoverageReportService coverageReportService;

    public CoverageReportJob(CoverageReportService coverageReportService) {
        this.coverageReportService = coverageReportService;
    }

    public br.voy.domain.entity.Destination run(String slug, Map<String, Double> ratesBySource) {
        return coverageReportService.verifyAndStore(slug, ratesBySource);
    }
}
