package br.voy.domain.ports;

import java.time.Duration;

public interface JobLockPort {

    boolean tryAcquire(String owner, Duration ttl);

    void release(String owner);

    boolean expired();

    void releaseAll();
}
