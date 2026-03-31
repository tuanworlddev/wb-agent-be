package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbStockSnapshotItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WbStockSnapshotItemRepository extends JpaRepository<WbStockSnapshotItemEntity, Long> {
    long countByShop_ShopId(Long shopId);

    List<WbStockSnapshotItemEntity> findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscChrtIdAsc(Long shopId);
}
