package com.project_x.file.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.project_x.file.MediaKind;
import com.project_x.file.entity.MediaAsset;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MediaUrlsTests {

    private final MediaUrls mediaUrls = new MediaUrls(new Cloudinary(ObjectUtils.asMap(
            "cloud_name", "test-cloud", "api_key", "test-key", "api_secret", "test-secret")));

    @Test
    void imageThumbnailIsASmallerCopy() {
        MediaAsset image = asset(MediaKind.IMAGE, "projectx/users/u/image/f-messages/abc");

        assertEquals("https://res.cloudinary.com/test-cloud/image/upload/c_limit,f_auto,q_auto,w_480/v1/projectx/users/u/image/f-messages/abc",
                mediaUrls.thumbnail(image));
    }

    @Test
    void videoThumbnailIsAStillFrame() {
        MediaAsset video = asset(MediaKind.VIDEO, "projectx/users/u/video/f-messages/abc");

        assertEquals("https://res.cloudinary.com/test-cloud/video/upload/c_limit,q_auto,w_480/v1/projectx/users/u/video/f-messages/abc.jpg",
                mediaUrls.thumbnail(video));
    }

    @Test
    void documentsHaveNoThumbnail() {
        assertNull(mediaUrls.thumbnail(asset(MediaKind.DOCUMENT, "projectx/users/u/document/f-messages/abc.pdf")));
    }

    private static MediaAsset asset(MediaKind kind, String publicId) {
        MediaAsset asset = new MediaAsset();
        asset.setId(UUID.randomUUID());
        asset.setKind(kind);
        asset.setPublicId(publicId);
        return asset;
    }
}
