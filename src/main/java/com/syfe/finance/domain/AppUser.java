package com.syfe.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Account credentials and contact details. */
@Entity
@Table(name = "app_user")
public class AppUser extends PersistentEntity {
    @Column(name = "username", nullable = false, updatable = false)
    private String username;

    @Column(name = "password_hash", nullable = false, updatable = false)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, updatable = false)
    private String fullName;

    @Column(name = "phone_number", nullable = false, updatable = false)
    private String phoneNumber;

    protected AppUser() {
    }

    /** Creates a new app user from validated values. */
    public AppUser(String username,
                   String passwordHash,
                   String fullName,
                   String phoneNumber) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.phoneNumber = phoneNumber;
    }

    /** @return the username */
    public String getUsername() {
        return username;
    }

    /** @return the encoded password for credential verification */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** @return the full name */
    public String getFullName() {
        return fullName;
    }

    /** @return the phone number */
    public String getPhoneNumber() {
        return phoneNumber;
    }
}
