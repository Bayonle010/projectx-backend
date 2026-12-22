package com.project_x.notification.service.impl;

import com.project_x.notification.email.AsyncEmailService;
import com.project_x.notification.email.EmailSender;
import com.project_x.notification.email.EmailSenderAddresses;
import com.project_x.notification.email.EmailService;
import com.project_x.notification.model.MessageType;
import com.project_x.notification.model.Param;
import com.project_x.notification.model.SendEmail;
import com.project_x.notification.service.MessagingHandler;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MessagingHandlerImpl implements MessagingHandler {
    private final EmailService emailService;
    private final AsyncEmailService asyncEmailService;
    private final EmailSenderAddresses senderAddresses;

    public MessagingHandlerImpl(EmailService emailService, AsyncEmailService asyncEmailService,
                                EmailSenderAddresses senderAddresses) {
        this.emailService = emailService;
        this.asyncEmailService = asyncEmailService;
        this.senderAddresses = senderAddresses;
    }

    @Override
    public void sendEmailNotificationToQueue(List<String> recipientsEmails, List<String> cc, List<String> bcc, MessageType messageType, String messageContentOrTemplateFile, String subject, EmailSender sender, List<Param> params, boolean inAsyncThread) {
        SendEmail sendEmail = new SendEmail();
        sendEmail.setRecipientsEmails(recipientsEmails);
        sendEmail.setCc(cc);
        sendEmail.setBcc(bcc);
        sendEmail.setMessageType(messageType);
        sendEmail.setMessageContentOrTemplateName(messageContentOrTemplateFile);
        sendEmail.setSubject(subject);
        sendEmail.setSender(senderAddresses.address(sender));
        sendEmail.setParams(params);

        if (inAsyncThread) {
            // Returns at once; failures are logged, not thrown.
            asyncEmailService.send(sendEmail);
        } else {
            // Waits for the send and throws if it fails.
            emailService.sendEmailWithParamMap(sendEmail);
        }
    }
}
