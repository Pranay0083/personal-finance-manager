package com.syfe.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** An account-specific default or custom category. */
@Entity
@Table(name = "category")
public class Category extends PersistentEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @Column(name = "name", nullable = false, updatable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false)
    private CategoryType type;

    @Column(name = "is_custom", nullable = false, updatable = false)
    private boolean custom;

    protected Category() {
    }

    /** Creates a new category from validated values. */
    public Category(AppUser user,
                    String name,
                    CategoryType type,
                    boolean custom) {
        this.user = user;
        this.name = name;
        this.type = type;
        this.custom = custom;
    }

    /** @return the owning account */
    public AppUser getUser() {
        return user;
    }

    /** @return the name */
    public String getName() {
        return name;
    }

    /** @return the type */
    public CategoryType getType() {
        return type;
    }

    /** @return whether this category was created by the user */
    public boolean isCustom() {
        return custom;
    }
}
