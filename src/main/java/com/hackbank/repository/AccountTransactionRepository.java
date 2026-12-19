package com.hackbank.repository;

import com.hackbank.domain.AccountTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface AccountTransactionRepository
        extends JpaRepository<AccountTransaction, UUID>, JpaSpecificationExecutor<AccountTransaction> {

    List<AccountTransaction> findByAccountId(UUID accountId);

    List<AccountTransaction> findByOperationId(UUID operationId);
}
