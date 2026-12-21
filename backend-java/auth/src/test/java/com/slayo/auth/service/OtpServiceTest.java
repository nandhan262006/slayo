package com.slayo.auth.service;

import com.slayo.auth.gallery.security.RateLimiter;
import com.slayo.auth.model.OtpCode;
import com.slayo.auth.repository.OtpCodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OtpServiceTest {

    private OtpCodeRepository codes;
    private EmailService emailService;
    private OtpService otp;

    @BeforeEach
    void setUp() {
        codes = mock(OtpCodeRepository.class);
        emailService = mock(EmailService.class);
        when(codes.save(any(OtpCode.class))).thenAnswer(invocation -> invocation.getArgument(0));
        otp = new OtpService(codes, emailService, new RateLimiter(), "test-secret", 10, 5);
    }

    private OtpCode issueAndCapture(String email, String[] codeOut) {
        otp.issue(email);
        org.mockito.ArgumentCaptor<OtpCode> saved = org.mockito.ArgumentCaptor.forClass(OtpCode.class);
        verify(codes).save(saved.capture());
        org.mockito.ArgumentCaptor<String> code = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendCode(org.mockito.ArgumentMatchers.eq(email), code.capture());
        codeOut[0] = code.getValue();
        return saved.getValue();
    }

    @Test
    void issuesSixDigitCodeAndVerifiesIt() {
        String[] code = new String[1];
        OtpCode entry = issueAndCapture("a@studio.com", code);

        assertEquals(6, code[0].length());
        assertTrue(code[0].matches("\\d{6}"));
        verify(codes).deleteByEmail("a@studio.com");

        when(codes.findTopByEmailAndConsumedFalseOrderByCreatedAtDesc("a@studio.com"))
                .thenReturn(Optional.of(entry));
        otp.verify("a@studio.com", code[0]);

        assertTrue(entry.isConsumed());
    }

    @Test
    void rejectsWrongCodeAndCountsTheAttempt() {
        String[] code = new String[1];
        OtpCode entry = issueAndCapture("b@studio.com", code);

        when(codes.findTopByEmailAndConsumedFalseOrderByCreatedAtDesc("b@studio.com"))
                .thenReturn(Optional.of(entry));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> otp.verify("b@studio.com", "000000"));

        assertEquals(400, error.getStatusCode().value());
        assertEquals(1, entry.getAttempts());
    }

    @Test
    void rejectsExpiredCode() {
        String[] code = new String[1];
        OtpCode entry = issueAndCapture("c@studio.com", code);
        entry.setExpiresAt(OffsetDateTime.now().minusMinutes(1));

        when(codes.findTopByEmailAndConsumedFalseOrderByCreatedAtDesc("c@studio.com"))
                .thenReturn(Optional.of(entry));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> otp.verify("c@studio.com", code[0]));

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void blocksWhenAttemptsExhausted() {
        String[] code = new String[1];
        OtpCode entry = issueAndCapture("d@studio.com", code);
        entry.setAttempts(5);

        when(codes.findTopByEmailAndConsumedFalseOrderByCreatedAtDesc("d@studio.com"))
                .thenReturn(Optional.of(entry));

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                () -> otp.verify("d@studio.com", code[0]));

        assertEquals(429, error.getStatusCode().value());
    }

    @Test
    void rejectsWhenNoCodeExists() {
        when(codes.findTopByEmailAndConsumedFalseOrderByCreatedAtDesc("e@studio.com"))
                .thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> otp.verify("e@studio.com", "123456"));
    }
}
