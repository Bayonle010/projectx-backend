package com.project_x.messaging.controller;

import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.SendMessageRequest;
import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.service.MessageService;
import com.project_x.messaging.service.SendMessageResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/conversations/{conversationId}/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    /** Sends a message; a retry with the same clientMessageId returns the saved one with 200. */
    @PostMapping
    public ResponseEntity<ApiResponse> send(
            @PathVariable UUID conversationId,
            @Valid @RequestBody SendMessageRequest request,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        SendMessageResult result = messageService.send(conversationId, request, authenticationIdentity);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;

        return ResponseEntity.status(status).body(ResponseUtil.success(
                status.value(),
                "Message sent",
                result.created() ? "Message saved" : "Message was already saved",
                result.message(),
                null
        ));
    }

    /**
     * The latest messages, listed oldest to newest. Pass metadata.nextCursor
     * as cursor to load the page of older messages before them. Limit
     * defaults to 30, max 100.
     */
    @GetMapping
    public ResponseEntity<ApiResponse> fetchHistory(
            @PathVariable UUID conversationId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        CursorPage<MessageResponse> history = messageService.fetchHistory(conversationId, cursor, limit, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                HttpStatus.OK.value(),
                "Messages fetched",
                "Messages fetched successfully",
                history.items(),
                history.meta()
        ));
    }
}
