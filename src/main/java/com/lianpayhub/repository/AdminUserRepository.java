package com.lianpayhub.repository;

import com.lianpayhub.domain.admin.AdminUser;
import com.lianpayhub.domain.admin.AdminUserStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from AdminUser a where a.username = ?1")
    Optional<AdminUser> lockByUsername(String username);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from AdminUser a where a.id = ?1")
    Optional<AdminUser> lockById(Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.List<AdminUser> findByStatusOrderById(AdminUserStatus status);
    Optional<AdminUser> findByUsername(String username);
    Page<AdminUser> findByUsernameContaining(String username, Pageable pageable);
    java.util.List<AdminUser> findAllByOrderByIdAsc();
    boolean existsByUsername(String username);
    long countByStatus(AdminUserStatus status);
}
