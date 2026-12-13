package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestParam;

class V1NearbyContractTest {

    @Test
    @DisplayName("V1 nearby keeps the 5km default radius")
    void v1DefaultRadiusStaysFiveKilometers() throws Exception {
        Method method =
                PlaceController.class.getDeclaredMethod(
                        "getNearbyPlaces",
                        Double.class,
                        Double.class,
                        Integer.class,
                        String.class,
                        String.class);
        RequestParam radius = method.getParameters()[2].getAnnotation(RequestParam.class);

        assertEquals("5000", radius.defaultValue());
    }
}
