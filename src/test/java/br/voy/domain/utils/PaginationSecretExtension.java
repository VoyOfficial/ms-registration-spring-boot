package br.voy.domain.utils;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/** Gives unit tests the same pagination key as src/test/resources/application.yaml. */
public class PaginationSecretExtension implements BeforeAllCallback {

    static final String TEST_KEY = "voy-pagination-secret-test-2024";

    @Override
    public void beforeAll(ExtensionContext context) {
        new PaginationTokenEncoder().setSecretKey(TEST_KEY);
    }
}
