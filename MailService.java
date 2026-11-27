package com.retailmanagement.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class MailService {
    @Autowired(required = false) private JavaMailSender sender;
    @Value("${app.mail.enabled}") private boolean enabled;
    @Value("${app.mail.from}") private String from;

    public void send(String to, String subject, String body) {
        if (!enabled || sender == null) {
            // Development convenience only: with mail disabled the message is written to the server log.
            log.warn("[MAIL DISABLED - DEV ONLY] To: {} | Subject: {} | Body: {}", to, subject, body);
            return;
        }
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from); m.setTo(to); m.setSubject(subject); m.setText(body);
            sender.send(m);
        } catch (Exception e) {
            log.error("Failed to send mail to {}: {}", to, e.getMessage());
        }
    }
}
