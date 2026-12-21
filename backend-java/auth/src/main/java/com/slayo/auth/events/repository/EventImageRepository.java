package com.slayo.auth.events.repository;

import com.slayo.auth.events.model.EventImage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface EventImageRepository extends JpaRepository<EventImage, Long> {

    List<EventImage> findAllByEventIdOrderByIdAsc(Long eventId);

    List<EventImage> findByEventIdAndStatusOrderByIdAsc(Long eventId, String status);

    Page<EventImage> findByEventIdAndStatusOrderByIdAsc(Long eventId, String status, Pageable pageable);

    Optional<EventImage> findByEventIdAndDriveFileId(Long eventId, String driveFileId);

    Optional<EventImage> findByIdAndEventId(Long id, Long eventId);

    Optional<EventImage> findFirstByEventIdAndStatusOrderByIdAsc(Long eventId, String status);

    long countByEventIdAndStatus(Long eventId, String status);

    @Transactional
    @Modifying
    @Query("delete from EventImage i where i.eventId = :eventId")
    int deleteAllByEventId(@Param("eventId") Long eventId);
}
