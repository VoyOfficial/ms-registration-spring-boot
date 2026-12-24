package br.voy.infrastructure.job;

import br.voy.domain.service.TouristHotspotDerivationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TouristHotspotDerivationJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final TouristHotspotDerivationService touristHotspotDerivationService;

    public TouristHotspotDerivationJob(
            TouristHotspotDerivationService touristHotspotDerivationService) {
        this.touristHotspotDerivationService = touristHotspotDerivationService;
    }

    public int run() {
        return touristHotspotDerivationService.deriveAll();
    }

    @Scheduled(cron = "${voy.jobs.tourist-hotspot.cron:0 45 4 * * *}")
    public void scheduled() {
        logger.info("TOURIST HOTSPOT DERIVATION JOB - created {}", run());
    }
}
