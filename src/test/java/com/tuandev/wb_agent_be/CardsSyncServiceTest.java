package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCursorDto;
import com.tuandev.wb_agent_be.service.CardsSyncPersistenceService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.ShopSyncLockService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import com.tuandev.wb_agent_be.service.WbShopRateLimiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CardsSyncServiceTest {

    @Mock
    private WbApiClient wbApiClient;

    @Mock
    private ShopService shopService;

    @Mock
    private WbShopCredentialsRepository credentialsRepository;

    @Mock
    private WbCredentialsCryptoService credentialsCryptoService;

    @Mock
    private CardsSyncPersistenceService persistenceService;

    @Mock
    private ShopSyncLockService syncLockService;

    @Mock
    private WbShopRateLimiterService rateLimiterService;

    @InjectMocks
    private CardsSyncService cardsSyncService;

    private static final Long USER_ID = 99L;
    private static final Long SHOP_ID = 1L;
    private WbShopEntity mockShop;
    private WbShopCredentialsEntity mockCreds;

    @BeforeEach
    void setup() {
        mockShop = new WbShopEntity();
        mockShop.setShopId(SHOP_ID);
        mockShop.setName("Test Shop");

        mockCreds = new WbShopCredentialsEntity();
        mockCreds.setWbApiKeyEncrypted("encrypted");

        lenient().when(shopService.getOwnedShopOrThrow(USER_ID, SHOP_ID)).thenReturn(mockShop);
        lenient().when(credentialsRepository.findById(SHOP_ID)).thenReturn(Optional.of(mockCreds));
        lenient().when(credentialsCryptoService.decrypt("encrypted")).thenReturn("test-api-key");
        lenient().when(syncLockService.acquireCardsSyncLock(SHOP_ID)).thenReturn(Optional.of("lock-token"));
        lenient().when(persistenceService.startSync(eq(SHOP_ID), any()))
                .thenReturn(new CardsSyncPersistenceService.SyncRunContext(10L, null, null));
    }

    @Test
    void syncCards_successfulOnePageSync_persistsAndCompletes() {
        WbCardListResponse response = new WbCardListResponse();
        WbCardDto dto = new WbCardDto();
        dto.setNmId(1001L);
        dto.setImtId(2001L);
        response.setCards(Collections.singletonList(dto));
        WbCursorDto cursor = new WbCursorDto();
        cursor.setNmId(1001L);
        cursor.setUpdatedAt("2025-01-01T00:00:00Z");
        cursor.setTotal(1);
        response.setCursor(cursor);

        when(wbApiClient.getCardsList(eq("test-api-key"), any(WbCardListRequest.class)))
                .thenReturn(Mono.just(response));
        when(persistenceService.persistPage(eq(SHOP_ID), anyList(), any(), any()))
                .thenReturn(new CardsSyncPersistenceService.PagePersistResult(1, OffsetDateTime.parse("2025-01-01T00:00:00Z"), 1001L));

        cardsSyncService.syncCards(USER_ID, SHOP_ID, 10, true);

        verify(rateLimiterService).acquireCardsPermit(SHOP_ID);
        verify(persistenceService).persistPage(eq(SHOP_ID), anyList(), any(), any());
        verify(persistenceService).completeSync(eq(10L), eq(SHOP_ID), eq(1), any(), eq(false));
        verify(syncLockService).releaseCardsSyncLock(SHOP_ID, "lock-token");
    }

    @Test
    void syncCards_usesSavedCursorWhenResuming() {
        when(persistenceService.startSync(eq(SHOP_ID), any()))
                .thenReturn(new CardsSyncPersistenceService.SyncRunContext(
                        10L,
                        OffsetDateTime.parse("2025-01-02T03:04:05Z"),
                        444L
                ));

        WbCardListResponse response = new WbCardListResponse();
        response.setCards(Collections.emptyList());

        ArgumentCaptor<WbCardListRequest> requestCaptor = ArgumentCaptor.forClass(WbCardListRequest.class);
        when(wbApiClient.getCardsList(eq("test-api-key"), requestCaptor.capture()))
                .thenReturn(Mono.just(response));

        cardsSyncService.syncCards(USER_ID, SHOP_ID, 10, false);

        WbCardListRequest.Cursor cursor = requestCaptor.getValue().getSettings().getCursor();
        assertEquals("2025-01-02T03:04:05Z", cursor.getUpdatedAt());
        assertEquals(444L, cursor.getNmID());
    }

    @Test
    void syncCards_failureAfterFirstPage_keepsProcessedCountAndFailsSync() {
        WbCardListResponse response = new WbCardListResponse();
        WbCardDto dto = new WbCardDto();
        dto.setNmId(1001L);
        dto.setImtId(2001L);
        response.setCards(Collections.singletonList(dto));
        WbCursorDto cursor = new WbCursorDto();
        cursor.setNmId(1001L);
        cursor.setUpdatedAt("2025-01-01T00:00:00Z");
        cursor.setTotal(10);
        response.setCursor(cursor);

        when(wbApiClient.getCardsList(eq("test-api-key"), any(WbCardListRequest.class)))
                .thenReturn(Mono.just(response))
                .thenThrow(new IllegalStateException("wb downstream failed"));
        when(persistenceService.persistPage(eq(SHOP_ID), anyList(), any(), any()))
                .thenReturn(new CardsSyncPersistenceService.PagePersistResult(1, OffsetDateTime.parse("2025-01-01T00:00:00Z"), 1001L));

        assertThrows(IllegalStateException.class, () -> cardsSyncService.syncCards(USER_ID, SHOP_ID, 10, false));

        verify(persistenceService).failSync(eq(10L), eq(SHOP_ID), eq(1), contains("wb downstream failed"));
        verify(persistenceService, never()).completeSync(anyLong(), anyLong(), anyInt(), any(), anyBoolean());
        verify(syncLockService).releaseCardsSyncLock(SHOP_ID, "lock-token");
    }

    @Test
    void syncCards_rejectsConcurrentSyncAttempt() {
        when(syncLockService.acquireCardsSyncLock(SHOP_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> cardsSyncService.syncCards(USER_ID, SHOP_ID, 10, false)
        );

        assertEquals(409, exception.getStatusCode().value());
        verifyNoInteractions(rateLimiterService, wbApiClient, persistenceService);
    }
}
