package com.project_x.review.service.impl;

import com.project_x.core.exception.AccessDeniedException;
import com.project_x.core.exception.ConflictException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.service.InteractionEventRecorder;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.review.dto.request.SavePropertyReviewRequest;
import com.project_x.review.dto.response.PropertyReviewResponse;
import com.project_x.review.entity.PropertyReview;
import com.project_x.review.enums.ReviewCommentStatus;
import com.project_x.review.enums.ReviewStatus;
import com.project_x.review.mapper.ReviewMapper;
import com.project_x.review.policy.ReviewEligibilityPolicy;
import com.project_x.review.repository.PropertyReviewRepository;
import com.project_x.review.repository.ReviewCommentRepository;
import com.project_x.review.repository.ReviewLikeRepository;
import com.project_x.review.service.PropertyReviewCommandService;
import com.project_x.user.entity.User;
import com.project_x.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PropertyReviewCommandServiceImpl
        implements PropertyReviewCommandService {

    private final PropertyReviewRepository reviewRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final ReviewEligibilityPolicy eligibilityPolicy;
    private final ReviewMapper reviewMapper;
    private final ReviewLikeRepository likeRepository;
    private final ReviewCommentRepository commentRepository;
    private final InteractionEventRecorder interactionEventRecorder;

    @Override
    @Transactional
    public PropertyReviewResponse create(UUID listingId, SavePropertyReviewRequest request, AuthenticationIdentity auth) {
        UUID reviewerId = UUID.fromString(auth.getId());

        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Property listing not found"));

        eligibilityPolicy.validate(listing, reviewerId);

        boolean alreadyReviewed =
                reviewRepository.existsByListing_IdAndReviewer_IdAndStatusNot(
                        listingId,
                        reviewerId,
                        ReviewStatus.DELETED
                );

        if (alreadyReviewed) {
            throw new ConflictException(
                    "You have already reviewed this property"
            );
        }

        User reviewer = userRepository.getReferenceById(reviewerId);

        PropertyReview review = reviewMapper.toEntity(request);
        review.setListing(listing);
        review.setReviewer(reviewer);

        PropertyReview savedReview = reviewRepository.save(review);

        recordRatingChange(reviewerId, listingId, null, savedReview.getOverallRating());

        return reviewMapper.toResponse(savedReview, 0, 0, false);
    }

    @Override
    @Transactional
    public PropertyReviewResponse update(UUID reviewId, SavePropertyReviewRequest request, AuthenticationIdentity auth) {
        UUID reviewerId = UUID.fromString(auth.getId());

        PropertyReview review = reviewRepository
                .findByIdAndStatus(reviewId, ReviewStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Property review not found"
                ));

        if (!review.getReviewer().getId().equals(reviewerId)) {
            throw new AccessDeniedException(
                    "You can only edit reviews you created"
            );
        }

        Integer previousOverallRating = review.getOverallRating();
        reviewMapper.updateEntity(review, request);
        PropertyReview savedReview = reviewRepository.save(review);

        recordRatingChange(
                reviewerId,
                review.getListing().getId(),
                previousOverallRating,
                savedReview.getOverallRating()
        );

        return reviewMapper.toResponse(
                savedReview,
                likeRepository.countByReview_Id(reviewId),
                commentRepository.countByReview_IdAndStatus(
                        reviewId,
                        ReviewCommentStatus.ACTIVE
                ),
                likeRepository.existsByReview_IdAndUser_Id(
                        reviewId,
                        reviewerId
                )
        );
    }

    @Override
    @Transactional
    public void delete(UUID reviewId, AuthenticationIdentity auth) {
        UUID reviewerId = UUID.fromString(auth.getId());

        PropertyReview review = reviewRepository
                .findByIdAndStatus(reviewId, ReviewStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Property review not found"
                ));

        if (!review.getReviewer().getId().equals(reviewerId)) {
            throw new AccessDeniedException(
                    "You can only delete reviews you created"
            );
        }

        Integer previousOverallRating = review.getOverallRating();
        review.setStatus(ReviewStatus.DELETED);
        reviewRepository.save(review);

        recordRatingChange(
                reviewerId,
                review.getListing().getId(),
                previousOverallRating,
                null
        );
    }

    private void recordRatingChange(
            UUID reviewerId,
            UUID listingId,
            Integer previousOverallRating,
            Integer currentOverallRating
    ) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("previousOverallRating", previousOverallRating);
        metadata.put("currentOverallRating", currentOverallRating);

        interactionEventRecorder.record(
                reviewerId,
                listingId,
                InteractionType.REVIEW_RATING_CHANGED,
                metadata
        );
    }
}
