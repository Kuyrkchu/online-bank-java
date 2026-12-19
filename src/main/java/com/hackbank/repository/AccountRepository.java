package com.hackbank.repository;

import com.hackbank.domain.Account;
import com.hackbank.domain.Currency;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    List<Account> findByOwnerId(UUID ownerId, Sort sort);

    List<Account> findByOwnerId(UUID ownerId);

    boolean existsByAccountNumber(String accountNumber);

    /**
     * Запрос-проекция: возвращает простые значения, не помещая сущность Account в контекст персистентности.
     */
    @Query("""
            select new com.hackbank.repository.AccountPreview(a.id, a.currency, a.owner.id, a.owner.blocked)
            from Account a
            where a.id = :id
            """)
    Optional<AccountPreview> findPreviewById(@Param("id") UUID id);

    @Query("""
            select new com.hackbank.repository.AccountPreview(a.id, a.currency, a.owner.id, a.owner.blocked)
            from Account a
            where a.accountNumber = :accountNumber
            """)
    Optional<AccountPreview> findPreviewByAccountNumber(@Param("accountNumber") String accountNumber);

    @Query("""
            select a.id
            from Account a
            where a.owner.id = :ownerId and a.currency = :currency
            """)
    List<UUID> findIdsByOwnerIdAndCurrency(@Param("ownerId") UUID ownerId, @Param("currency") Currency currency);

    /**
     * Захватывает блокировку строки на запись (SELECT ... FOR UPDATE) до конца текущей транзакции.
     * Сущность загружается из БД заново, поэтому вызывающий код не должен загружать тот же Account
     * раньше в этом же контексте персистентности (для проверок до блокировки используйте проекции выше).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);
}
