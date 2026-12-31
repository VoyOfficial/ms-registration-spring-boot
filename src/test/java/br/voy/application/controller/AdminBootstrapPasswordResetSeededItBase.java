package br.voy.application.controller;

import org.junit.jupiter.api.BeforeEach;

abstract class AdminBootstrapPasswordResetSeededItBase extends AdminBootstrapPasswordResetItBase {

    @BeforeEach
    void seedDefaultAdminFixture() {
        seedDefaultAdmin();
    }
}
