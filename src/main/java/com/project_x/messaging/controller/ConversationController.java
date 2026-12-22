package com.project_x.messaging.controller;

import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.StartConversationRequest;
import com.project_x.messaging.dto.response.ConversationResponse;
import com.project_x.messaging.dto.response.UnreadSummaryResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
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

    /**
     * The viewer's inbox, most recent activity first, each with its unread
     * count. Pass metadata.nextCursor as cursor for the next page. search
     * matches the other person's name or the listing address.
     */
    @GetMapping
    public ResponseEntity<ApiResponse> fetchInbox(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String search,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        CursorPage<ConversationResponse> inbox = conversationService.fetchInbox(cursor, limit, search, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                HttpStatus.OK.value(),
                "Conversations fetched",
                "Conversations fetched successfully",
                inbox.items(),
                inbox.meta()
        ));
    }

    /** Totals for the Messages menu badge. */
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse> fetchUnreadSummary(
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        UnreadSummaryResponse response = conversationService.fetchUnreadSummary(authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                HttpStatus.OK.value(),
                "Unread count fetched",
                "Unread count fetched successfully",
                response,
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
