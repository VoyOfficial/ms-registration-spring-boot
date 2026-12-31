package br.voy.application.controller;

import org.junit.jupiter.api.BeforeEach;

abstract class AdminBootstrapPasswordResetSeededMvcItBase
        extends AdminBootstrapPasswordResetMvcItBase {

    @BeforeEach
    void seedDefaultAdminFixture() {
        seedDefaultAdmin();
    }
}
