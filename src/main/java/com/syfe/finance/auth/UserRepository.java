package com.syfe.finance.auth;

import com.syfe.finance.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

/** Account lookup using the same comparison as the unique email index. */
public interface UserRepository extends JpaRepository<AppUser, Long> {
    /** Finds an account using the case-insensitive email index. */
    @Query("select u from AppUser u where lower(u.username) = lower(:username)")
    Optional<AppUser> findByUsernameIgnoreCase(String username);
}
