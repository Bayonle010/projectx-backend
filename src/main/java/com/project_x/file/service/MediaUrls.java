package com.project_x.file.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.project_x.file.MediaKind;
import com.project_x.file.entity.MediaAsset;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Builds delivery URLs from a stored asset. Nothing is fetched: Cloudinary
 * applies the transformation in the URL the first time it is requested.
 */
@Component
@RequiredArgsConstructor
public class MediaUrls {

    static final int THUMBNAIL_WIDTH = 480;

    private final Cloudinary cloudinary;

    /**
     * A small image for chat bubbles and grids, at most {@value #THUMBNAIL_WIDTH}px
     * wide; for a video, a frame from it. Null for documents.
     */
    public String thumbnail(MediaAsset asset) {
        if (asset.getPublicId() == null) {
            return null;
        }
        return switch (asset.getKind()) {
            case IMAGE -> cloudinary.url().secure(true)
                    .transformation(new Transformation().width(THUMBNAIL_WIDTH).crop("limit")
                            .fetchFormat("auto").quality("auto"))
                    .generate(asset.getPublicId());
            case VIDEO -> cloudinary.url().secure(true).resourceType(MediaKind.VIDEO.resourceType()).format("jpg")
                    .transformation(new Transformation().width(THUMBNAIL_WIDTH).crop("limit").quality("auto"))
                    .generate(asset.getPublicId());
            case DOCUMENT -> null;
        };
    }
}
