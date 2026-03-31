package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class WbAnalyticsRepositoryConstraintTest {

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Test
    void duplicateSnapshotForSameWindow_violatesUniqueConstraint() {
        Fixture fixture = createFixture("analytics-a@test.com");

        snapshotRepository.saveAndFlush(snapshot(fixture, 5L));
        assertThrows(Exception.class, () -> snapshotRepository.saveAndFlush(snapshot(fixture, 7L)));
    }

    @Test
    void duplicateHistoryForSameDay_violatesUniqueConstraint() {
        Fixture fixture = createFixture("analytics-b@test.com");

        historyRepository.saveAndFlush(history(fixture, 5L));
        assertThrows(Exception.class, () -> historyRepository.saveAndFlush(history(fixture, 7L)));
    }

    private Fixture createFixture(String email) {
        WbUserEntity user = userRepository.saveAndFlush(WbUserEntity.builder()
                .email(email)
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        WbShopEntity shop = shopRepository.saveAndFlush(WbShopEntity.builder()
                .user(user)
                .name("Analytics Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(1001L);
        card.setImtId(2001L);
        card.setTitle("Analytics Card");
        card.setIsActive(true);
        card = cardRepository.saveAndFlush(card);

        return new Fixture(shop, card);
    }

    private WbAnalyticsProductSnapshotEntity snapshot(Fixture fixture, Long orderCount) {
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(fixture.shop());
        snapshot.setCard(fixture.card());
        snapshot.setNmId(fixture.card().getNmId());
        snapshot.setSelectedStartDate(LocalDate.of(2026, 2, 1));
        snapshot.setSelectedEndDate(LocalDate.of(2026, 2, 28));
        snapshot.setPastStartDate(LocalDate.of(2026, 1, 4));
        snapshot.setPastEndDate(LocalDate.of(2026, 1, 31));
        snapshot.setSelectedOrderCount(orderCount);
        snapshot.setSyncedAt(OffsetDateTime.now());
        return snapshot;
    }

    private WbAnalyticsProductHistoryEntity history(Fixture fixture, Long orderCount) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(fixture.shop());
        history.setCard(fixture.card());
        history.setNmId(fixture.card().getNmId());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(LocalDate.of(2026, 2, 28));
        history.setOrderCount(orderCount);
        history.setSyncedAt(OffsetDateTime.now());
        return history;
    }

    private record Fixture(WbShopEntity shop, WbCardEntity card) {
    }
}
