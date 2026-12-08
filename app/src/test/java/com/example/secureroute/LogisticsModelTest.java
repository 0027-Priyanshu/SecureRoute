package com.example.secureroute;

import com.example.secureroute.data.model.AuthModels.AuthResponse;
import com.example.secureroute.data.model.OrderModels.CreateOrderRequest;
import com.google.gson.Gson;

import org.junit.Test;

import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class LogisticsModelTest {

    @Test
    public void gsonParsesAuthResponseAndOrderRequest() {
        Gson gson = new Gson();
        String json = "{\"token\":\"jwt-abc\",\"tokenType\":\"Bearer\",\"expiresInMs\":3600000,"
                + "\"user\":{\"id\":\"u1\",\"email\":\"c@sr.local\",\"fullName\":\"Alice\",\"role\":\"CUSTOMER\",\"active\":true}}";
        AuthResponse parsed = gson.fromJson(json, AuthResponse.class);
        assertNotNull(parsed);
        assertEquals("jwt-abc", parsed.token);
        assertEquals("CUSTOMER", parsed.user.role);

        CreateOrderRequest req = new CreateOrderRequest(
                "Warehouse A", "Home B", "Bob", "9999999999", "Parcel", new BigDecimal("2.5"), "Fragile"
        );
        String serialized = gson.toJson(req);
        assertEquals(req.recipientName, gson.fromJson(serialized, CreateOrderRequest.class).recipientName);
    }
}
