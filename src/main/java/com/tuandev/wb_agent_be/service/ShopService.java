package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopResponse;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShopService {

    private final WbShopRepository shopRepository;
    private final WbShopCredentialsRepository credentialsRepository;
    private final WbUserRepository userRepository;
    private final WbCredentialsCryptoService credentialsCryptoService;
    private final WbShopCredentialValidationService credentialValidationService;

    @Transactional
    public ShopResponse createShop(Long userId, ShopRequest request) {
        WbUserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        credentialValidationService.validateOrThrow(request.getWbApiKey());

        WbShopEntity shop = WbShopEntity.builder()
                .user(user)
                .name(request.getName())
                .status(ShopStatus.ACTIVE)
                .build();
        shop = shopRepository.save(shop);

        WbShopCredentialsEntity creds = WbShopCredentialsEntity.builder()
                .shop(shop)
                .wbApiKeyEncrypted(credentialsCryptoService.encrypt(request.getWbApiKey()))
                .wbApiKeyMasked(credentialsCryptoService.mask(request.getWbApiKey()))
                .build();
        credentialsRepository.save(creds);

        return new ShopResponse(shop.getShopId(), shop.getName(), shop.getStatus().name());
    }

    public List<ShopResponse> getUserShops(Long userId) {
        return shopRepository.findAllByUser_UserId(userId).stream()
                .map(s -> new ShopResponse(s.getShopId(), s.getName(), s.getStatus().name()))
                .collect(Collectors.toList());
    }

    public WbShopEntity getOwnedShopOrThrow(Long userId, Long shopId) {
        return shopRepository.findByShopIdAndUser_UserId(shopId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop not found"));
    }

    public WbShopEntity getShopOrThrow(Long shopId) {
        return shopRepository.findById(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop not found"));
    }
}
