package br.voy.domain.ports;

public interface AccessTokenIssuer {

    String issue(Long userId);
}
