package com.campusfix;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class RecoveryMail {
    private final JavaMailSender mail;
    private final String from;
    private final String origin;
    private final org.springframework.jdbc.core.JdbcTemplate db;
    private final boolean configured;

    RecoveryMail(JavaMailSender mail, @Value("${campus.mail-from}") String from,
                 @Value("${campus.frontend}") String origin, org.springframework.jdbc.core.JdbcTemplate db,
                 @Value("${SMTP_HOST:}") String host) {
        this.db = db;
        this.configured = !host.isBlank();
        this.mail = mail;
        this.from = from;
        this.origin = origin;
    }

    @Async
    @TransactionalEventListener
    public void activate(InvitationController.Activation event) {
        if (!configured) return;
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(event.email());
        message.setSubject("Activate your CampusFix+ account");
        message.setText("Your account request was approved. Set your password within three days using this one-time link.\n"
            + origin + "/invite#token=" + event.token());
        try {
            mail.send(message);
            db.update("update invitations set delivery_status='SENT' where id=? and digest=?",
                event.id(), Tokens.hash(event.token()));
        } catch (MailException failure) {
            LoggerFactory.getLogger(RecoveryMail.class).warn("Activation delivery pending. Check SMTP configuration.");
        }
    }

    @Async
    @TransactionalEventListener
    public void send(PasswordService.Recovery event) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(event.email());
        message.setSubject("Reset your CampusFix+ password");
        message.setText("Open this one-time link to reset your password:\n" + origin
            + "/reset-password#token=" + event.token() + "\nIf you did not request this, ignore this email.");
        try {
            mail.send(message);
        } catch (MailException failure) {
            LoggerFactory.getLogger(RecoveryMail.class).error("Password recovery delivery failed. Check SMTP configuration.");
        }
    }
}
