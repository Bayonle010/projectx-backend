package com.project_x.messaging.controller;

import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.MessageReceiptRequest;
import com.project_x.messaging.dto.response.MessageReceiptResponse;
import com.project_x.messaging.service.MessageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Receipts sent by the recipient's app. Each call covers every message the
 * other person sent up to and including upToMessageId.
 */
@RestController
@RequestMapping("/api/v1/conversations/{conversationId}")
@RequiredArgsConstructor
public class MessageReceiptController {

    private final MessageService messageService;

    /** Call when the app has received messages, even if the chat is not open. */
    @PostMapping("/delivered")
    public ResponseEntity<ApiResponse> markDelivered(
            @PathVariable UUID conversationId,
            @Valid @RequestBody MessageReceiptRequest request,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        MessageReceiptResponse response = messageService.markDelivered(conversationId, request, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                HttpStatus.OK.value(), "Messages marked as delivered", "Delivery receipt recorded", response, null));
    }

    /** Call while the chat is open and the messages are on screen. */
    @PostMapping("/read")
    public ResponseEntity<ApiResponse> markRead(
            @PathVariable UUID conversationId,
            @Valid @RequestBody MessageReceiptRequest request,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        MessageReceiptResponse response = messageService.markRead(conversationId, request, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                HttpStatus.OK.value(), "Messages marked as read", "Read receipt recorded", response, null));
    }
}
