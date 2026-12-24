package br.voy.domain.ports;

import java.time.LocalDate;

public interface DestinationQuotaPort {

    boolean tryConsume(long destinationId, LocalDate usageDate, int limit);
}
