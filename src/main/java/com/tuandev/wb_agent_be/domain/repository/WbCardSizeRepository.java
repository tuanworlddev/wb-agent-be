package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface WbCardSizeRepository extends JpaRepository<WbCardSizeEntity, Long> {
    long countByCard_Shop_ShopId(Long shopId);

    List<WbCardSizeEntity> findAllByCard_Shop_ShopIdOrderByChrtIdAsc(Long shopId);

    List<WbCardSizeEntity> findAllByCard_Shop_ShopIdAndChrtIdIn(Long shopId, Collection<Long> chrtIds);
}
