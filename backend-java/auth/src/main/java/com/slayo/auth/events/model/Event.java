package com.slayo.auth.events.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;

/**
 * A studio event backed by one Google Drive folder. Its public gallery lives
 * at /g/{slug}; images are stored in R2 and tracked in EventImage.
 */
@Entity
@Table(
        name = "events",
        uniqueConstraints = @UniqueConstraint(name = "uq_events_slug", columnNames = "slug"),
        indexes = {
                @Index(name = "idx_events_studio", columnList = "studio_id"),
                @Index(name = "idx_events_last_synced", columnList = "last_synced_at")
        })
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "studio_id", nullable = false)
    private Long studioId;

    @Column(nullable = false, length = 300)
    private String name;

    @Column(nullable = false, length = 200)
    private String slug;

    @Column(name = "drive_folder_id", nullable = false, length = 200)
    private String driveFolderId;

    @Column(name = "drive_folder_url", nullable = false, length = 1000)
    private String driveFolderUrl;

    /** pending | importing | syncing | ready | error */
    @Column(name = "sync_status", nullable = false, length = 20)
    private String syncStatus = "pending";

    @Column(name = "last_synced_at")
    private OffsetDateTime lastSyncedAt;

    @Column(name = "last_sync_error", length = 1000)
    private String lastSyncError;

    @Column(name = "photo_count", nullable = false)
    private int photoCount = 0;

    @Column(name = "sync_total", nullable = false)
    private int syncTotal = 0;

    @Column(name = "sync_processed", nullable = false)
    private int syncProcessed = 0;

    @Column(name = "cover_image_id")
    private Long coverImageId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getStudioId() {
        return studioId;
    }

    public void setStudioId(Long studioId) {
        this.studioId = studioId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getDriveFolderId() {
        return driveFolderId;
    }

    public void setDriveFolderId(String driveFolderId) {
        this.driveFolderId = driveFolderId;
    }

    public String getDriveFolderUrl() {
        return driveFolderUrl;
    }

    public void setDriveFolderUrl(String driveFolderUrl) {
        this.driveFolderUrl = driveFolderUrl;
    }

    public String getSyncStatus() {
        return syncStatus;
    }

    public void setSyncStatus(String syncStatus) {
        this.syncStatus = syncStatus;
    }

    public OffsetDateTime getLastSyncedAt() {
        return lastSyncedAt;
    }

    public void setLastSyncedAt(OffsetDateTime lastSyncedAt) {
        this.lastSyncedAt = lastSyncedAt;
    }

    public String getLastSyncError() {
        return lastSyncError;
    }

    public void setLastSyncError(String lastSyncError) {
        this.lastSyncError = lastSyncError;
    }

    public int getPhotoCount() {
        return photoCount;
    }

    public void setPhotoCount(int photoCount) {
        this.photoCount = photoCount;
    }

    public int getSyncTotal() {
        return syncTotal;
    }

    public void setSyncTotal(int syncTotal) {
        this.syncTotal = syncTotal;
    }

    public int getSyncProcessed() {
        return syncProcessed;
    }

    public void setSyncProcessed(int syncProcessed) {
        this.syncProcessed = syncProcessed;
    }

    public Long getCoverImageId() {
        return coverImageId;
    }

    public void setCoverImageId(Long coverImageId) {
        this.coverImageId = coverImageId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
