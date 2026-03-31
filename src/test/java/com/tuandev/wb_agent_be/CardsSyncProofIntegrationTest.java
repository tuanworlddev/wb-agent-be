package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardSizeDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCursorDto;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

@SpringBootTest
class CardsSyncProofIntegrationTest {

    @Autowired
    private CardsSyncService cardsSyncService;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbShopCredentialsRepository credentialsRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbCardSizeRepository cardSizeRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbCredentialsCryptoService cryptoService;

    @MockitoBean
    private WbApiClient wbApiClient;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.ShopSyncLockService syncLockService;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.WbShopRateLimiterService rateLimiterService;

    private Long userId;
    private Long shopId;

    @BeforeEach
    void setUp() {
        reset(wbApiClient, syncLockService, rateLimiterService);
        doNothing().when(rateLimiterService).acquireCardsPermit(any());
        when(syncLockService.acquireCardsSyncLock(any())).thenReturn(Optional.of(UUID.randomUUID().toString()));
        doNothing().when(syncLockService).releaseCardsSyncLock(any(), any());

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        userId = user.getUserId();

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Proof Shop " + UUID.randomUUID())
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        credentialsRepository.save(WbShopCredentialsEntity.builder()
                .shop(shop)
                .wbApiKeyEncrypted(cryptoService.encrypt("proof-token"))
                .wbApiKeyMasked(cryptoService.mask("proof-token"))
                .build());
    }

    @AfterEach
    void tearDown() {
        cardSizeRepository.deleteAll();
        cardRepository.deleteAll();
        syncLogRepository.deleteAll();
        syncStateRepository.deleteAll();
        credentialsRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void syncTwice_isIdempotentAndUpdatesExistingRows() {
        when(wbApiClient.getCardsList(eq("proof-token"), any(WbCardListRequest.class)))
                .thenReturn(Mono.just(response(card(1001L, "first-title", 5001L), cursor("2025-01-01T00:00:00Z", 1001L, 1))))
                .thenReturn(Mono.just(response(card(1001L, "updated-title", 5001L), cursor("2025-01-01T00:00:00Z", 1001L, 1))));

        cardsSyncService.syncCards(userId, shopId, 10, true);

        WbCardEntity firstCard = cardRepository.findByShop_ShopIdAndNmId(shopId, 1001L).orElseThrow();
        Long firstCardId = firstCard.getId();
        OffsetDateTime firstSyncedAt = firstCard.getSyncedAt();
        WbCardSizeEntity firstSize = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).getFirst();
        Long firstSizeId = firstSize.getId();

        cardsSyncService.syncCards(userId, shopId, 10, true);

        List<WbCardEntity> cards = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
        List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId);

        assertEquals(1, cards.size());
        assertEquals(1, sizes.size());
        assertEquals(Set.of(1001L), cards.stream().map(WbCardEntity::getNmId).collect(Collectors.toSet()));
        assertEquals(Set.of(5001L), sizes.stream().map(WbCardSizeEntity::getChrtId).collect(Collectors.toSet()));

        WbCardEntity updatedCard = cards.getFirst();
        assertEquals(firstCardId, updatedCard.getId());
        assertEquals("updated-title", updatedCard.getTitle());
        assertTrue(updatedCard.getSyncedAt().isAfter(firstSyncedAt) || updatedCard.getSyncedAt().isEqual(firstSyncedAt));
        assertEquals(firstSizeId, sizes.getFirst().getId());
    }

    @Test
    void interruptedSync_resumesFromCommittedCursor() {
        when(wbApiClient.getCardsList(eq("proof-token"), any(WbCardListRequest.class)))
                .thenReturn(Mono.just(response(card(1001L, "page-1", 5001L), cursor("2025-01-01T00:00:00Z", 1001L, 1))))
                .thenThrow(new IllegalStateException("simulated interruption"));

        assertThrows(IllegalStateException.class, () -> cardsSyncService.syncCards(userId, shopId, 1, false));

        WbSyncStateEntity failedState = syncStateRepository.findByShopIdAndSyncName(shopId, "cards").orElseThrow();
        assertEquals(SyncStatus.FAILED, failedState.getStatus());
        assertEquals(1001L, failedState.getCursorNmId());
        assertEquals(1, cardRepository.countByShop_ShopId(shopId));

        ArgumentCaptor<WbCardListRequest> requestCaptor = ArgumentCaptor.forClass(WbCardListRequest.class);
        when(wbApiClient.getCardsList(eq("proof-token"), requestCaptor.capture()))
                .thenReturn(Mono.just(response(card(1002L, "page-2", 5002L), cursor("2025-01-01T00:05:00Z", 1002L, 1))))
                .thenReturn(Mono.just(emptyResponse()));

        cardsSyncService.syncCards(userId, shopId, 1, false);

        WbCardListRequest resumedRequest = requestCaptor.getAllValues().getFirst();
        assertEquals(
                OffsetDateTime.parse("2025-01-01T00:00:00Z"),
                OffsetDateTime.parse(resumedRequest.getSettings().getCursor().getUpdatedAt())
        );
        assertEquals(1001L, resumedRequest.getSettings().getCursor().getNmID());
        assertEquals(2, cardRepository.countByShop_ShopId(shopId));

        WbSyncStateEntity completedState = syncStateRepository.findByShopIdAndSyncName(shopId, "cards").orElseThrow();
        assertEquals(SyncStatus.COMPLETED, completedState.getStatus());

        WbSyncLogEntity latestLog = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "cards").orElseThrow();
        assertEquals(SyncStatus.COMPLETED, latestLog.getStatus());
    }

    @Test
    void fullSyncWithMissingCards_marksRowsInactiveInsteadOfDeleting() {
        when(wbApiClient.getCardsList(eq("proof-token"), any(WbCardListRequest.class)))
                .thenReturn(Mono.just(response(card(1001L, "active-card", 5001L), cursor("2025-01-01T00:00:00Z", 1001L, 1))));

        cardsSyncService.syncCards(userId, shopId, 10, false);

        WbCardEntity activeCard = cardRepository.findByShop_ShopIdAndNmId(shopId, 1001L).orElseThrow();
        assertTrue(Boolean.TRUE.equals(activeCard.getIsActive()));

        when(wbApiClient.getCardsList(eq("proof-token"), any(WbCardListRequest.class)))
                .thenReturn(Mono.just(emptyResponse()));

        cardsSyncService.syncCards(userId, shopId, 10, false);

        WbCardEntity inactiveCard = cardRepository.findByShop_ShopIdAndNmId(shopId, 1001L).orElseThrow();
        assertFalse(Boolean.TRUE.equals(inactiveCard.getIsActive()));
        assertEquals(1, cardRepository.countByShop_ShopId(shopId));
    }

    private WbCardListResponse response(WbCardDto card, WbCursorDto cursor) {
        WbCardListResponse response = new WbCardListResponse();
        response.setCards(List.of(card));
        response.setCursor(cursor);
        return response;
    }

    private WbCardListResponse emptyResponse() {
        WbCardListResponse response = new WbCardListResponse();
        response.setCards(List.of());
        response.setCursor(null);
        return response;
    }

    private WbCardDto card(Long nmId, String title, Long chrtId) {
        WbCardDto cardDto = new WbCardDto();
        cardDto.setNmId(nmId);
        cardDto.setImtId(nmId + 1000);
        cardDto.setTitle(title);
        cardDto.setVendorCode("vc-" + nmId);
        cardDto.setCreatedAt("2025-01-01T00:00:00Z");
        cardDto.setUpdatedAt("2025-01-01T00:00:00Z");

        WbCardSizeDto sizeDto = new WbCardSizeDto();
        sizeDto.setChrtId(chrtId);
        sizeDto.setTechSize("M");
        sizeDto.setWbSize("46");
        sizeDto.setSkus(List.of("sku-" + chrtId));
        cardDto.setSizes(List.of(sizeDto));
        return cardDto;
    }

    private WbCursorDto cursor(String updatedAt, Long nmId, Integer total) {
        WbCursorDto cursor = new WbCursorDto();
        cursor.setUpdatedAt(updatedAt);
        cursor.setNmId(nmId);
        cursor.setTotal(total);
        return cursor;
    }
}
