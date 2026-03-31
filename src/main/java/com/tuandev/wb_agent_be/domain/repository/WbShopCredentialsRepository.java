package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WbShopCredentialsRepository extends JpaRepository<WbShopCredentialsEntity, Long> {
    Optional<WbShopCredentialsEntity> findByShop_ShopId(Long shopId);
}
