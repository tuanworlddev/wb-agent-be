package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WbShopRepository extends JpaRepository<WbShopEntity, Long> {
    List<WbShopEntity> findAllByUser_UserId(Long userId);

    Optional<WbShopEntity> findByShopIdAndUser_UserId(Long shopId, Long userId);

    List<WbShopEntity> findAllByStatus(ShopStatus status);
}
