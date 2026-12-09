package org.awaydays.usermanagementservice.repository;

import jakarta.persistence.LockModeType;

import org.awaydays.commons.authorization.Role;
import org.awaydays.usermanagementservice.model.AccountState;
import org.awaydays.usermanagementservice.model.Profile;
import org.awaydays.usermanagementservice.repository.model.AccountEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<AccountEntity, UUID> {
    @EntityGraph(attributePaths = "roles")
    List<AccountEntity> findAllByOrderByLoginKeyAsc();

    @EntityGraph(attributePaths = "roles")
    @Query("""
            select a from AccountEntity a
            where a.tenantId = :tenantId and :excludedRole not member of a.roles
            order by a.loginKey
            """)
    List<AccountEntity> tenantAccounts(UUID tenantId, Role excludedRole);

    boolean existsByTenantIdOrPendingTenant(UUID tenantId, UUID pendingTenant);

    default Optional<AccountEntity> byUsername(String username) {
        return findByLoginKey(Profile.loginKey(username));
    }

    @EntityGraph(attributePaths = "roles")
    Optional<AccountEntity> findByLoginKey(String loginKey);

    @EntityGraph(attributePaths = "roles")
    @Query("""
            select a from AccountEntity a where a.subject = :subject
              and a.state in (org.awaydays.usermanagementservice.model.AccountState.ACTIVE,
                              org.awaydays.usermanagementservice.model.AccountState.RENAMING)
            """)
    Optional<AccountEntity> activeBySubject(UUID subject);

    default void reserve(UUID id, Profile profile) {
        save(new AccountEntity(id, profile));
    }

    @Transactional
    @Modifying
    @Query("""
            update AccountEntity a set a.subject = :subject,
                a.state = org.awaydays.usermanagementservice.model.AccountState.ACTIVE
            where a.id = :id and a.state = org.awaydays.usermanagementservice.model.AccountState.CREATING
            """)
    void activate(UUID id, UUID subject);

    @Transactional
    @Modifying
    @Query("""
            update AccountEntity a set a.loginKey = :loginKey,
                a.pendingProfile = :pendingProfile, a.pendingTenant = :pendingTenant,
                a.state = org.awaydays.usermanagementservice.model.AccountState.RENAMING
            where a.id = :id and a.state = org.awaydays.usermanagementservice.model.AccountState.ACTIVE
            """)
    void stageRename(UUID id, String loginKey, String pendingProfile, UUID pendingTenant);

    @Transactional
    @Modifying
    @Query("""
            update AccountEntity a set a.loginKey = :loginKey,
                a.pendingProfile = null, a.pendingTenant = null,
                a.state = org.awaydays.usermanagementservice.model.AccountState.ACTIVE
            where a.id = :id and a.state = org.awaydays.usermanagementservice.model.AccountState.RENAMING
            """)
    void cancelRename(UUID id, String loginKey);

    @EntityGraph(attributePaths = "roles")
    @Query("""
            select a from AccountEntity a
            where a.state in (org.awaydays.usermanagementservice.model.AccountState.RENAMING,
                              org.awaydays.usermanagementservice.model.AccountState.DELETING)
            """)
    List<AccountEntity> unfinishedChanges();

    @Transactional
    default void edit(UUID id, Profile profile) {
        findByIdAndStateIn(id, List.of(AccountState.ACTIVE, AccountState.RENAMING))
                .ifPresent(accountEntity -> accountEntity.completeEdit(profile));
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccountEntity> findByIdAndStateIn(UUID id, List<AccountState> states);

    @Transactional
    @Modifying
    @Query("""
            update AccountEntity a set a.state = org.awaydays.usermanagementservice.model.AccountState.DELETING
            where a.id = :id
            """)
    void markDeleting(UUID id);

    @Transactional
    @Modifying
    @Query("delete from AccountEntity a where a.id = :id")
    void remove(UUID id);
}
