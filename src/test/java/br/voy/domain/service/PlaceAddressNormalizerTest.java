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
        // cenary
        // action
        // validation
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros, 2659",
                        "Avenida Borges de Medeiros, 2659 - Centro"));
    }

    @Test
    @DisplayName("CEP is not treated as the door number")
    void cepIsNotTheDoorNumber() {
        // cenary
        // action
        // validation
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
        // cenary
        // action
        // validation
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros", "Avenida Borges de Medeiros, 2659"));
    }

    @Test
    @DisplayName("Different streets with the same door number do not match")
    void differentStreetsSameNumberDoNotMatch() {
        // cenary
        // action
        // validation
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores, 100", "Rua das Pedras, 100"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores, 100, Gramado", "Rua das Pedras, 100, Gramado"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. das Hortensias, 2536 - Vila Suica, Gramado",
                        "Rua Sao Pedro, 2536 - Vila Suica, Gramado"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua Sao Pedro, 100", "Rua Pedro Alvares Cabral, 100"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros, 2659", "Rua Medeiros, 2659"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua Madre Veronica, 100", "Rua Veronica, 100"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor("Rua Sao Pedro, 100", "Rua Pedro, 100"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor("Rua São Pedro, 100", "Rua Pedro, 100"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor("Rua Dom Pedro, 100", "Rua Pedro, 100"));
        assertFalse(PlaceAddressNormalizer.sameStreetAndDoor("Gramado, 100", "Gramado, 100"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores, 100", "Travessa das Flores, 100"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Praca das Flores, 100", "Rua das Flores, 100"));
    }

    @Test
    @DisplayName("Short street tokens and normalized titles keep street identity")
    void shortTokensAndTitlesKeepStreetIdentity() {
        // cenary
        // action
        // validation
        assertTrue(PlaceAddressNormalizer.sameStreetAndDoor("Rua da Paz, 10", "Rua da Paz, 10"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros, 2659", "Avenida Borges de Medeiros, 2659"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Estr. Profa. Elvira Apolo Benetti, 1699",
                        "Estrada Profa Elvira Apolo Benetti, 1699"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua Dr. Silva, 50", "Rua Doutor Silva, 50"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua Sao Pedro, 100", "Rua São Pedro, 100"));
    }

    @Test
    @DisplayName("Equal street cores match when neither side has a street type")
    void equalCoresMatchWithoutStreetType() {
        // cenary
        // action
        // validation
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Borges de Medeiros, 2659", "Borges de Medeiros, 2659"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Borges de Medeiros, 2659", "Borges de Medeiros, 2659 - Centro"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Av. Borges de Medeiros, 2659", "Borges de Medeiros, 2659"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Borges de Medeiros, 2659", "Borges de Medeiros, 2660"));
        assertFalse(PlaceAddressNormalizer.sameStreetAndDoor("Gramado, 100", "Gramado, 100"));
    }

    @Test
    @DisplayName("Different sala values do not match")
    void differentSalaDoesNotMatch() {
        // cenary
        // action
        // validation
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores, 100 sala 2", "Rua das Flores, 100 sala 5"));
    }

    @Test
    @DisplayName("Numbers inside the street name are not the door")
    void streetNameNumbersAreNotTheDoor() {
        // cenary
        // action
        // validation
        assertEquals("150", PlaceAddressNormalizer.doorNumber("Rua 7 de Setembro, 150"));
        assertEquals("200", PlaceAddressNormalizer.doorNumber("Rua 15 de Novembro, 200"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua 7 de Setembro, 150", "Rua 7 de Setembro, 200"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua 7 de Setembro, 150", "Rua 7 de Setembro, 150"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua 15 de Novembro, 80", "Rua 15 de Novembro, 90"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua 15 de Novembro, 80", "Rua 15 de Novembro, 80"));
        assertEquals("150", PlaceAddressNormalizer.doorNumber("Rua 7 de Setembro 150"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua 7 de Setembro 150", "Rua 7 de Setembro, 150"));
        assertEquals("100", PlaceAddressNormalizer.doorNumber("Rua das Flores 100 apto 12"));
        assertFalse(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores 100 apto 12", "Rua das Flores 200 apto 12"));
        assertEquals("100", PlaceAddressNormalizer.doorNumber("Rua das Flores, sala 2, 100"));
        assertTrue(
                PlaceAddressNormalizer.sameStreetAndDoor(
                        "Rua das Flores, sala 2, 100", "Rua das Flores, 100"));
    }
}
