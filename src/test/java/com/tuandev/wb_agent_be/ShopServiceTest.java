package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopResponse;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import com.tuandev.wb_agent_be.service.WbShopCredentialValidationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShopServiceTest {

    @Mock
    private WbShopRepository shopRepository;

    @Mock
    private WbShopCredentialsRepository credentialsRepository;

    @Mock
    private WbUserRepository userRepository;

    @Mock
    private WbCredentialsCryptoService credentialsCryptoService;

    @Mock
    private WbShopCredentialValidationService credentialValidationService;

    @InjectMocks
    private ShopService shopService;

    @Test
    void createShop_validatesAndStoresEncryptedCredentials() {
        WbUserEntity user = WbUserEntity.builder()
                .userId(5L)
                .email("seller@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build();
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(credentialsCryptoService.encrypt("wb-token")).thenReturn("encrypted-token");
        when(credentialsCryptoService.mask("wb-token")).thenReturn("wbto...oken");
        when(shopRepository.save(any(WbShopEntity.class))).thenAnswer(invocation -> {
            WbShopEntity shop = invocation.getArgument(0);
            shop.setShopId(21L);
            return shop;
        });
        doNothing().when(credentialValidationService).validateOrThrow("wb-token");

        ShopRequest request = new ShopRequest();
        request.setName("Main Shop");
        request.setWbApiKey("wb-token");

        ShopResponse response = shopService.createShop(5L, request);

        assertEquals(21L, response.getShopId());
        assertEquals("Main Shop", response.getName());
        assertEquals(ShopStatus.ACTIVE.name(), response.getStatus());
        verify(credentialValidationService).validateOrThrow("wb-token");

        ArgumentCaptor<WbShopCredentialsEntity> captor = ArgumentCaptor.forClass(WbShopCredentialsEntity.class);
        verify(credentialsRepository).save(captor.capture());
        assertEquals("encrypted-token", captor.getValue().getWbApiKeyEncrypted());
        assertEquals("wbto...oken", captor.getValue().getWbApiKeyMasked());
        assertNotEquals("wb-token", captor.getValue().getWbApiKeyEncrypted());
    }
}
