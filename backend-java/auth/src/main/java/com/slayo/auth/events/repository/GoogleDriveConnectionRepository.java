package com.slayo.auth.events.repository;

import com.slayo.auth.events.model.GoogleDriveConnection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GoogleDriveConnectionRepository extends JpaRepository<GoogleDriveConnection, Long> {

    Optional<GoogleDriveConnection> findByOwnerId(Long ownerId);

    void deleteByOwnerId(Long ownerId);
}
