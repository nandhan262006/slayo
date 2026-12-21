package com.slayo.auth.gallery.repository;

import com.slayo.auth.gallery.model.Gallery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GalleryRepository extends JpaRepository<Gallery, Long> {

    Optional<Gallery> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<Gallery> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    Optional<Gallery> findBySlugAndOwnerId(String slug, Long ownerId);
}
