package br.voy.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlaceAddressNormalizerTest {

    @Test
    @DisplayName("Av. and Avenida match when the door number is the same")
    void avenueAbbreviationMatches() {
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros, 2659",
                        "Avenida Borges de Medeiros, 2659 - Centro"));
    }

    @Test
    @DisplayName("CEP is not treated as the door number")
    void cepIsNotTheDoorNumber() {
        assertEquals(
                "2659",
                PlaceAddressNormalizer.doorNumber(
                        "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros, 2659 - Centro, Gramado - RS, 95670-000",
                        "Avenida Borges de Medeiros 2659"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros, 95670-000", "Avenida Borges de Medeiros, 2659"));
    }

    @Test
    @DisplayName("An address without a door number does not match")
    void addressWithoutDoorDoesNotMatch() {
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros", "Avenida Borges de Medeiros, 2659"));
    }

    @Test
    @DisplayName("Different streets with the same door number do not match")
    void differentStreetsSameNumberDoNotMatch() {
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores, 100", "Rua das Pedras, 100"));
    }

    @Test
    @DisplayName("Different sala values do not match")
    void differentSalaDoesNotMatch() {
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores, 100 sala 2", "Rua das Flores, 100 sala 5"));
    }
}
