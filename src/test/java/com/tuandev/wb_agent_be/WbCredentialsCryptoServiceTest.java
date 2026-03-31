package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WbCredentialsCryptoServiceTest {

    private static final String TEST_KEY = "dGVzdC1rZXktMzItYnl0ZXMtbG9uZy1mb3ItYWVzISE=";

    @Test
    void encryptDecrypt_roundTripsAndUsesRandomIv() {
        WbCredentialsCryptoService cryptoService = new WbCredentialsCryptoService();
        ReflectionTestUtils.setField(cryptoService, "encryptionKeyBase64", TEST_KEY);
        ReflectionTestUtils.invokeMethod(cryptoService, "init");

        String encrypted1 = cryptoService.encrypt("wb-secret-token-123456");
        String encrypted2 = cryptoService.encrypt("wb-secret-token-123456");

        assertNotEquals(encrypted1, encrypted2);
        assertEquals("wb-secret-token-123456", cryptoService.decrypt(encrypted1));
        assertTrue(cryptoService.mask("wb-secret-token-123456").startsWith("wb-s"));
        assertTrue(cryptoService.mask("wb-secret-token-123456").endsWith("3456"));
    }
}
