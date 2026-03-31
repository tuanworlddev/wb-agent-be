package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbWarehouseRepository extends JpaRepository<WbWarehouseEntity, Long> {
    List<WbWarehouseEntity> findAllByShop_ShopIdAndWbWarehouseIdIn(Long shopId, Collection<Long> wbWarehouseIds);

    List<WbWarehouseEntity> findAllByShop_ShopIdOrderByWbWarehouseIdAsc(Long shopId);

    Optional<WbWarehouseEntity> findByShop_ShopIdAndWbWarehouseId(Long shopId, Long wbWarehouseId);

    long countByShop_ShopId(Long shopId);

    @Modifying
    @Query("""
            update WbWarehouseEntity warehouse
            set warehouse.isActive = false
            where warehouse.shop.shopId = :shopId
              and warehouse.isActive = true
              and (warehouse.syncedAt is null or warehouse.syncedAt < :runStartedAt)
            """)
    int markInactiveForShopBefore(Long shopId, OffsetDateTime runStartedAt);
}
