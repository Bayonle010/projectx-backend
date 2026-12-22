package com.project_x.notification.email;

import com.project_x.notification.model.SendEmail;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends an email on the email thread pool so the caller returns at once.
 *
 * <p>{@code @Async} only applies when the method is public and called from
 * another bean, through Spring's proxy; that is why this is its own class.
 * The pool is {@link EmailAsyncConfig#emailExecutor()}.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncEmailService {

    private final EmailService emailService;

    @Async(EmailAsyncConfig.EMAIL_EXECUTOR)
    public void send(SendEmail email) {
        try {
            emailService.sendEmailWithParamMap(email);
        } catch (RuntimeException exception) {
            // EmailService has logged the details; nothing is waiting for this result.
            log.warn("Background email to {} was not sent", email.getRecipientsEmails());
        }
    }
}
