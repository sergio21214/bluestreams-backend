package com.spmf;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "user_favorite",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_favorite_profile_media",
                columnNames = {"profile_id", "media_id"}
        ),
        indexes = {
                @Index(
                        name = "idx_user_favorite_profile",
                        columnList = "profile_id"
                )
        }
)
public class UserFavorite extends PanacheEntity {

    @Column(name = "profile_id", nullable = false)
    public Long profileId;

    @Column(name = "media_id", nullable = false)
    public Long mediaId;

    @Column(name = "created_at", nullable = false)
    public LocalDateTime createdAt = LocalDateTime.now();
}
