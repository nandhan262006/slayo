package com.slayo.auth.repository;

import com.slayo.auth.model.OtpCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OtpCodeRepository extends JpaRepository<OtpCode, Long> {

    Optional<OtpCode> findTopByEmailAndConsumedFalseOrderByCreatedAtDesc(String email);

    void deleteByEmail(String email);
}
