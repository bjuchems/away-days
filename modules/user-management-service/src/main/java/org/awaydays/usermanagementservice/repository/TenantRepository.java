package org.awaydays.usermanagementservice.repository;

import org.awaydays.usermanagementservice.model.Tenant;
import org.awaydays.usermanagementservice.repository.model.TenantEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<TenantEntity, UUID> {
    List<Tenant> findAllByOrderByNameAsc();

    Optional<Tenant> findTenantById(UUID id);

    @Transactional
    @Modifying
    @Query("update TenantEntity t set t.name = :name where t.id = :id")
    int rename(UUID id, String name);

    @Transactional
    @Modifying
    @Query("delete from TenantEntity t where t.id = :id")
    int delete(UUID id);
}
