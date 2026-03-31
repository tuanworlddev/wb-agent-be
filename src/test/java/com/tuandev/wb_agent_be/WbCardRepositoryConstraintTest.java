package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class WbCardRepositoryConstraintTest {

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Test
    void duplicateNmIdWithinSameShop_violatesUniqueConstraint() {
        WbShopEntity shop = createShop("seller-a@test.com", "Shop A");

        WbCardEntity first = createCard(shop, 101L);
        WbCardEntity second = createCard(shop, 101L);

        cardRepository.saveAndFlush(first);
        assertThrows(Exception.class, () -> cardRepository.saveAndFlush(second));
    }

    @Test
    void duplicateChrtIdWithinSameCard_violatesUniqueConstraint() {
        WbShopEntity shop = createShop("seller-b@test.com", "Shop B");
        WbCardEntity card = createCard(shop, 202L);

        WbCardSizeEntity first = new WbCardSizeEntity();
        first.setChrtId(5001L);
        first.setTechSize("M");
        first.setWbSize("46");

        WbCardSizeEntity second = new WbCardSizeEntity();
        second.setChrtId(5001L);
        second.setTechSize("L");
        second.setWbSize("48");

        card.addSize(first);
        card.addSize(second);

        assertThrows(Exception.class, () -> cardRepository.saveAndFlush(card));
    }

    private WbShopEntity createShop(String email, String shopName) {
        WbUserEntity user = WbUserEntity.builder()
                .email(email)
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build();
        user = userRepository.saveAndFlush(user);

        WbShopEntity shop = WbShopEntity.builder()
                .user(user)
                .name(shopName)
                .status(ShopStatus.ACTIVE)
                .build();
        return shopRepository.saveAndFlush(shop);
    }

    private WbCardEntity createCard(WbShopEntity shop, Long nmId) {
        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(nmId);
        card.setImtId(nmId + 1000);
        card.setTitle("Title " + nmId);
        card.setIsActive(true);
        return card;
    }
}
