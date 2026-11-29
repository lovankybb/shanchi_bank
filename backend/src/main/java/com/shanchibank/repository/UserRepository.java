package com.shanchibank.repository;

import com.shanchibank.domain.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByPhoneNumber(String phoneNumber);

    Optional<UserEntity> findByKeycloakId(UUID keycloakId);

    boolean existsByPhoneNumber(String phoneNumber);
}
