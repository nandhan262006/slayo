package com.slayo.auth.events.repository;

import com.slayo.auth.events.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    Optional<Event> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<Event> findAllByStudioIdOrderByCreatedAtDesc(Long studioId);

    Optional<Event> findByIdAndStudioId(Long id, Long studioId);

    @Transactional
    @Modifying
    @Query("update Event e set e.name = :name, e.updatedAt = :now where e.id = :id and e.studioId = :studioId")
    int rename(@Param("id") Long id,
               @Param("studioId") Long studioId,
               @Param("name") String name,
               @Param("now") OffsetDateTime now);

    @Transactional
    @Modifying
    @Query("update Event e set e.syncStatus = :status, e.syncTotal = :total, "
            + "e.syncProcessed = :processed, e.lastSyncError = :error, e.updatedAt = :now "
            + "where e.id = :id")
    int updateProgress(@Param("id") Long id,
                       @Param("status") String status,
                       @Param("total") int total,
                       @Param("processed") int processed,
                       @Param("error") String error,
                       @Param("now") OffsetDateTime now);

    @Transactional
    @Modifying
    @Query("update Event e set e.syncStatus = :status, e.photoCount = :photoCount, "
            + "e.syncTotal = :total, e.syncProcessed = :processed, e.lastSyncedAt = :syncedAt, "
            + "e.lastSyncError = :error, e.updatedAt = :now where e.id = :id")
    int updateCompleted(@Param("id") Long id,
                        @Param("status") String status,
                        @Param("photoCount") int photoCount,
                        @Param("total") int total,
                        @Param("processed") int processed,
                        @Param("syncedAt") OffsetDateTime syncedAt,
                        @Param("error") String error,
                        @Param("now") OffsetDateTime now);

    @Transactional
    @Modifying
    @Query("update Event e set e.syncStatus = :status, e.lastSyncError = :error, e.updatedAt = :now "
            + "where e.id = :id")
    int updateError(@Param("id") Long id,
                    @Param("status") String status,
                    @Param("error") String error,
                    @Param("now") OffsetDateTime now);
}
