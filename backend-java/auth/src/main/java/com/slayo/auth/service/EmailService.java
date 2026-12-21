package com.slayo.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final boolean forceConsole;
    private final String mailHost;
    private final String from;

    public EmailService(
            JavaMailSender mailSender,
            @Value("${slayo.otp.console:false}") boolean forceConsole,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${slayo.otp.from:no-reply@slayo.app}") String from) {
        this.mailSender = mailSender;
        this.forceConsole = forceConsole;
        this.mailHost = mailHost;
        this.from = from;
    }

    /**
     * Sends the verification code. Delivery problems are logged, never thrown:
     * a failed send must not roll back a registration (the user can resend).
     */
    public void sendCode(String email, String code) {
        if (forceConsole || mailHost == null || mailHost.isBlank()) {
            log.info("[OTP] verification code for {} is {}", email, code);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Your SLAYO verification code");
        message.setText("Your SLAYO verification code is " + code
                + "\n\nIt expires in a few minutes. If you did not sign up, ignore this email.");
        try {
            mailSender.send(message);
        } catch (RuntimeException failed) {
            log.error("Failed to send OTP email to {}: {}", email, failed.getMessage());
        }
    }
}
