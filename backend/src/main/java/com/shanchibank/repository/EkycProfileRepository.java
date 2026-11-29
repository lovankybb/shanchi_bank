package com.shanchibank.repository;

import com.shanchibank.domain.entity.EkycProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EkycProfileRepository extends JpaRepository<EkycProfileEntity, UUID> {

    Optional<EkycProfileEntity> findByUserId(UUID userId);

    boolean existsByIdCardNumber(String idCardNumber);
}
