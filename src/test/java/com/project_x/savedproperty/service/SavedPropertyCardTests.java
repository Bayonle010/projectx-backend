package com.project_x.savedproperty.service;

import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.service.InteractionEventRecorder;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.savedproperty.dto.SavedPropertyCardProjection;
import com.project_x.savedproperty.dto.SavedPropertyResponse;
import com.project_x.savedproperty.entity.SavedProperty;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import com.project_x.savedproperty.service.impl.SavedPropertyServiceImpl;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SavedPropertyCardTests {

    @Test
    void preservesBookmarkIdentityOrderAndIdempotentInteraction() {
        SavedPropertyRepository savedRepository = mock(SavedPropertyRepository.class);
        ListingRepository listingRepository = mock(ListingRepository.class);
        ListingImageRepository imageRepository = mock(ListingImageRepository.class);
        UserService userService = mock(UserService.class);
        InteractionEventRecorder recorder = mock(InteractionEventRecorder.class);
        SavedPropertyServiceImpl service = new SavedPropertyServiceImpl(savedRepository,
                listingRepository, imageRepository, new AvailablePropertyResponseBuilder(), userService, recorder);
        UUID userId = UUID.randomUUID();
        AuthenticationIdentity identity = AuthenticationIdentity.builder().id(userId.toString()).build();
        when(userService.fetchAuthenticatedUser(identity)).thenReturn(User.builder().id(userId).build());
        UUID listingId = UUID.randomUUID();
        UUID bookmarkId = UUID.randomUUID();
        SavedPropertyCardProjection first = card(listingId, bookmarkId);
        SavedPropertyCardProjection second = card(UUID.randomUUID(), UUID.randomUUID());
        when(listingRepository.existsByIdAndStatus(listingId, ListingStatus.PUBLISHED)).thenReturn(true);
        when(savedRepository.insertIfAbsent(any(), eq(userId), eq(listingId))).thenReturn(1, 0);
        when(savedRepository.findSavedCard(userId, listingId)).thenReturn(Optional.of(first));
        when(savedRepository.findSavedCards(userId, ListingStatus.PUBLISHED, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(0, 20), 2));

        SavedPropertyResponse saved = service.save(listingId, identity);
        assertThat(service.save(listingId, identity)).isEqualTo(saved);
        verify(recorder).record(userId, listingId, InteractionType.BOOKMARKED);
        assertThat(saved.savedPropertyId()).isEqualTo(bookmarkId);
        assertThat(saved.property().id()).isEqualTo(listingId);
        assertThat(saved.property().isBookmarked()).isTrue();
        assertThat(saved.savedAt()).isEqualTo(first.getSavedAt());
        var page = service.fetch(1L, 20L, identity);
        assertThat(page.getContent()).extracting(SavedPropertyResponse::savedPropertyId)
                .containsExactly(bookmarkId, second.getSavedPropertyId());
        assertThat(page.getSort().getOrderFor("createdAt").isDescending()).isTrue();
        assertThat(page.getContent().getFirst().property().locationMatchLevel()).isNull();
    }

    @Test
    void removingAnUnknownBookmarkIsNotFoundAndRecordsNothing() {
        SavedPropertyRepository savedRepository = mock(SavedPropertyRepository.class);
        UserService userService = mock(UserService.class);
        InteractionEventRecorder recorder = mock(InteractionEventRecorder.class);
        SavedPropertyServiceImpl service = new SavedPropertyServiceImpl(savedRepository,
                mock(ListingRepository.class), mock(ListingImageRepository.class),
                new AvailablePropertyResponseBuilder(), userService, recorder);
        UUID userId = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        AuthenticationIdentity identity = AuthenticationIdentity.builder().id(userId.toString()).build();
        when(userService.fetchAuthenticatedUser(identity)).thenReturn(User.builder().id(userId).build());
        SavedProperty bookmark = SavedProperty.builder().id(UUID.randomUUID()).build();
        when(savedRepository.findByUser_IdAndListing_Id(userId, listingId))
                .thenReturn(Optional.of(bookmark), Optional.empty());

        service.remove(listingId, identity);
        verify(savedRepository).delete(bookmark);
        verify(recorder).record(userId, listingId, InteractionType.BOOKMARK_REMOVED);

        UUID unknownId = UUID.randomUUID();
        when(savedRepository.findByUser_IdAndListing_Id(userId, unknownId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.remove(unknownId, identity))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Bookmark not found");
        assertThatThrownBy(() -> service.remove(listingId, identity))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(savedRepository).delete(any());
        verify(recorder, never()).record(userId, unknownId, InteractionType.BOOKMARK_REMOVED);
    }

    private SavedPropertyCardProjection card(UUID listingId, UUID bookmarkId) {
        SavedPropertyCardProjection card = mock(SavedPropertyCardProjection.class);
        when(card.getId()).thenReturn(listingId);
        when(card.getSavedPropertyId()).thenReturn(bookmarkId);
        when(card.getSavedAt()).thenReturn(Instant.now());
        return card;
    }
}
