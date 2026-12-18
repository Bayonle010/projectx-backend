package com.project_x.listing.repository;

import com.project_x.listing.entity.ListingImage;
import com.project_x.listing.dto.projection.PropertyCoverProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ListingImageRepository extends JpaRepository<ListingImage, UUID> {
    boolean existsByPublicId(String publicId);

    @Query("""
            SELECT image.listing.id AS listingId, image.url AS url
            FROM ListingImage image
            WHERE image.listing.id IN :listingIds AND image.position = :position
            """)
    List<PropertyCoverProjection> findByListing_IdInAndPosition(
            @Param("listingIds") Collection<UUID> listingIds,
            @Param("position") Integer position);
}
