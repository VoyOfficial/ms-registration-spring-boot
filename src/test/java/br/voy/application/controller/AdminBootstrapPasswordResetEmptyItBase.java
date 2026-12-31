package br.voy.application.controller;

import org.junit.jupiter.api.BeforeEach;

abstract class AdminBootstrapPasswordResetEmptyItBase extends AdminBootstrapPasswordResetItBase {

    @BeforeEach
    void prepareEmptyDatabase() {
        cleanDatabase();
    }
}
