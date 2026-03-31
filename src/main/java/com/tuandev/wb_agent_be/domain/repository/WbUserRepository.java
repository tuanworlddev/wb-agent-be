package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WbUserRepository extends JpaRepository<WbUserEntity, Long> {
    Optional<WbUserEntity> findByEmail(String email);
}
