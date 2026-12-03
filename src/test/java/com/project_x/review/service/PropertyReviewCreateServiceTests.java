package com.project_x.review.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.review.dto.request.SavePropertyReviewRequest;
import com.project_x.review.entity.PropertyReview;
import com.project_x.review.enums.ReviewStatus;
import com.project_x.review.mapper.ReviewMapper;
import com.project_x.review.policy.ReviewEligibilityPolicy;
import com.project_x.review.repository.PropertyReviewRepository;
import com.project_x.review.repository.ReviewCommentRepository;
import com.project_x.review.repository.ReviewLikeRepository;
import com.project_x.review.service.impl.PropertyReviewCommandServiceImpl;
import com.project_x.user.entity.User;
import com.project_x.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyReviewCreateServiceTests {

    @Test
    void deletedReviewDoesNotPreventCreatingANewActiveReview() {
        UUID listingId = UUID.randomUUID();
        UUID reviewerId = UUID.randomUUID();
        Listing listing = Listing.builder().id(listingId).build();
        User reviewer = User.builder()
                .id(reviewerId)
                .firstname("Test")
                .lastname("Reviewer")
                .build();
        AtomicReference<ReviewStatus> excludedStatus = new AtomicReference<>();
        AtomicReference<PropertyReview> savedReview = new AtomicReference<>();
        AtomicReference<InteractionType> interactionType = new AtomicReference<>();
        AtomicReference<Map<String, Object>> interactionMetadata = new AtomicReference<>();

        PropertyReviewRepository reviewRepository = repository(
                PropertyReviewRepository.class,
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "existsByListing_IdAndReviewer_IdAndStatusNot" -> {
                        excludedStatus.set((ReviewStatus) arguments[2]);
                        yield false;
                    }
                    case "save" -> {
                        PropertyReview review = (PropertyReview) arguments[0];
                        review.setId(UUID.randomUUID());
                        savedReview.set(review);
                        yield review;
                    }
                    default -> defaultValue(method.getReturnType());
                }
        );
        ListingRepository listingRepository = repository(
                ListingRepository.class,
                (proxy, method, arguments) -> method.getName().equals("findById")
                        ? Optional.of(listing)
                        : defaultValue(method.getReturnType())
        );
        UserRepository userRepository = repository(
                UserRepository.class,
                (proxy, method, arguments) -> method.getName().equals("getReferenceById")
                        ? reviewer
                        : defaultValue(method.getReturnType())
        );
        ReviewLikeRepository likeRepository = repository(
                ReviewLikeRepository.class,
                (proxy, method, arguments) -> defaultValue(method.getReturnType())
        );
        ReviewCommentRepository commentRepository = repository(
                ReviewCommentRepository.class,
                (proxy, method, arguments) -> defaultValue(method.getReturnType())
        );
        ReviewEligibilityPolicy eligibilityPolicy = (property, userId) -> {
        };
        PropertyReviewCommandServiceImpl service =
                new PropertyReviewCommandServiceImpl(
                        reviewRepository,
                        listingRepository,
                        userRepository,
                        eligibilityPolicy,
                        new ReviewMapper(),
                        likeRepository,
                        commentRepository,
                        (userId, propertyId, type, metadata) -> {
                            interactionType.set(type);
                            interactionMetadata.set(metadata);
                            return UUID.randomUUID();
                        }
                );

        service.create(
                listingId,
                new SavePropertyReviewRequest(4, 4, 4, 4, 4, "New review"),
                AuthenticationIdentity.builder()
                        .id(reviewerId.toString())
                        .build()
        );

        assertThat(excludedStatus.get()).isEqualTo(ReviewStatus.DELETED);
        assertThat(savedReview.get()).isNotNull();
        assertThat(savedReview.get().getStatus()).isEqualTo(ReviewStatus.ACTIVE);
        assertThat(savedReview.get().getListing().getId()).isEqualTo(listingId);
        assertThat(savedReview.get().getReviewer().getId()).isEqualTo(reviewerId);
        assertThat(interactionType.get())
                .isEqualTo(InteractionType.REVIEW_RATING_CHANGED);
        assertThat(interactionMetadata.get())
                .containsEntry("currentOverallRating", 4)
                .containsEntry("previousOverallRating", null);
    }

    @SuppressWarnings("unchecked")
    private <T> T repository(
            Class<T> repositoryType,
            InvocationHandler handler
    ) {
        return (T) Proxy.newProxyInstance(
                repositoryType.getClassLoader(),
                new Class<?>[]{repositoryType},
                handler
        );
    }

    private Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == char.class) {
            return '\0';
        }
        if (returnType == long.class) {
            return 0L;
        }
        return 0;
    }
}
