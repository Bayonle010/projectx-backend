package com.project_x.messaging.controller;

import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.StartConversationRequest;
import com.project_x.messaging.dto.response.ConversationResponse;
import com.project_x.messaging.service.ConversationService;
import com.project_x.messaging.service.StartConversationResult;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/conversations")
@RequiredArgsConstructor
public class ConversationController {

    private final ConversationService conversationService;

    /** Opens the seeker's conversation about a listing, creating it on first use. */
    @PostMapping
    public ResponseEntity<ApiResponse> start(
            @Valid @RequestBody StartConversationRequest request,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        StartConversationResult result = conversationService.start(request.listingId(), authenticationIdentity);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;

        return ResponseEntity.status(status).body(ResponseUtil.success(
                status.value(),
                result.created() ? "Conversation started" : "Conversation fetched",
                result.created() ? "A new conversation was started" : "Existing conversation returned",
                result.conversation(),
                null
        ));
    }

    @GetMapping("/{conversationId}")
    public ResponseEntity<ApiResponse> fetch(
            @PathVariable UUID conversationId,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        ConversationResponse response = conversationService.fetch(conversationId, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                HttpStatus.OK.value(),
                "Conversation fetched",
                "Conversation fetched successfully",
                response,
                null
        ));
    }
}
