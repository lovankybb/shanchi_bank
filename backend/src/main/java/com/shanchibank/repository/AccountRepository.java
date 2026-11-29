package com.shanchibank.repository;

import com.shanchibank.domain.entity.AccountEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<AccountEntity, String> {

    List<AccountEntity> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    boolean existsByAccountNumber(String accountNumber);
}
