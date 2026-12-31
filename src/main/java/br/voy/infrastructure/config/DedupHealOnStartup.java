package br.voy.infrastructure.config;

import br.voy.domain.service.EntityResolutionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class DedupHealOnStartup {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());
    private final EntityResolutionService entityResolutionService;
    private final boolean healOnStartup;

    @Autowired
    public DedupHealOnStartup(
            EntityResolutionService entityResolutionService,
            @Value("${voy.places.dedup.heal-on-startup:true}") boolean healOnStartup) {
        this.entityResolutionService = entityResolutionService;
        this.healOnStartup = healOnStartup;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        startAsync();
    }

    public void startAsync() {
        if (!healOnStartup) {
            return;
        }
        Thread thread = new Thread(this::heal, "dedup-heal-on-startup");
        thread.setDaemon(true);
        thread.start();
    }

    public void heal() {
        try {
            int applied = entityResolutionService.healAddressDuplicates();
            logger.info("DEDUP HEAL ON STARTUP - applied {}", applied);
        } catch (RuntimeException ex) {
            logger.warn("DEDUP HEAL ON STARTUP - skipped: {}", ex.getMessage());
        }
    }
}
