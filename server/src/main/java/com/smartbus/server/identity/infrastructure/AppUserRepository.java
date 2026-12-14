package com.smartbus.server.identity.infrastructure;

import com.smartbus.common.domain.Role;
import com.smartbus.server.identity.domain.AppUser;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<AppUser> findAllByRoleInOrderByCreatedAtDesc(Collection<Role> roles);
}
