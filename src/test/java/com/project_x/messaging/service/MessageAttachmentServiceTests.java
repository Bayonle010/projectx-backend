package com.project_x.messaging.service;

import com.project_x.core.exception.BadRequestException;
import com.project_x.file.MediaEntityType;
import com.project_x.file.MediaKind;
import com.project_x.file.MediaStatus;
import com.project_x.file.MediaUsageType;
import com.project_x.file.entity.MediaAsset;
import com.project_x.file.entity.MediaAssetUsage;
import com.project_x.file.repository.MediaAssetRepository;
import com.project_x.file.service.MediaAssetUsageService;
import com.project_x.file.service.MediaUrls;
import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.project_x.messaging.dto.response.MessageAttachmentResponse;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MessageAttachmentServiceTests {

    private final MediaAssetRepository mediaAssetRepository = mock(MediaAssetRepository.class);
    private final MediaAssetUsageService mediaAssetUsageService = mock(MediaAssetUsageService.class);
    private final MediaUrls mediaUrls = new MediaUrls(new Cloudinary(ObjectUtils.asMap(
            "cloud_name", "test-cloud", "api_key", "test-key", "api_secret", "test-secret")));
    private final MessageAttachmentService service =
            new MessageAttachmentService(mediaAssetRepository, mediaAssetUsageService, mediaUrls);

    private final UUID senderId = UUID.randomUUID();

    @Test
    void returnsTheSendersReadyFilesInTheOrderGiven() {
        MediaAsset first = asset(senderId, MediaStatus.READY);
        MediaAsset second = asset(senderId, MediaStatus.READY);
        when(mediaAssetRepository.findAllById(any())).thenReturn(List.of(first, second));

        assertThat(service.requireAttachable(senderId, List.of(second.getId(), first.getId())))
                .containsExactly(second, first);
    }

    @Test
    void noFilesNeedsNoLookup() {
        assertThat(service.requireAttachable(senderId, null)).isEmpty();
        assertThat(service.requireAttachable(senderId, List.of())).isEmpty();
        verifyNoInteractions(mediaAssetRepository);
    }

    @Test
    void someoneElsesFileIsTreatedAsMissing() {
        MediaAsset foreign = asset(UUID.randomUUID(), MediaStatus.READY);
        when(mediaAssetRepository.findAllById(any())).thenReturn(List.of(foreign));

        assertThatThrownBy(() -> service.requireAttachable(senderId, List.of(foreign.getId())))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("was not found in your uploads");
    }

    @Test
    void unknownFileIsRejected() {
        when(mediaAssetRepository.findAllById(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.requireAttachable(senderId, List.of(UUID.randomUUID())))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void unfinishedUploadIsRejected() {
        MediaAsset pending = asset(senderId, MediaStatus.PENDING);
        when(mediaAssetRepository.findAllById(any())).thenReturn(List.of(pending));

        assertThatThrownBy(() -> service.requireAttachable(senderId, List.of(pending.getId())))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("has not finished uploading");
    }

    @Test
    void sameFileTwiceIsRejected() {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> service.requireAttachable(senderId, List.of(id, id)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("only once");
    }

    @Test
    void emptyIdIsRejected() {
        assertThatThrownBy(() -> service.requireAttachable(senderId, Arrays.asList(UUID.randomUUID(), null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void loadGroupsFilesByMessageKeepingOrder() {
        UUID messageA = UUID.randomUUID();
        UUID messageB = UUID.randomUUID();
        MediaAsset a1 = asset(senderId, MediaStatus.READY);
        MediaAsset a2 = asset(senderId, MediaStatus.READY);
        MediaAsset b1 = asset(senderId, MediaStatus.READY);
        when(mediaAssetUsageService.findWithAssets(MediaEntityType.MESSAGE, List.of(messageA, messageB),
                MediaUsageType.MESSAGE_ATTACHMENT))
                .thenReturn(List.of(usage(messageA, a1), usage(messageA, a2), usage(messageB, b1)));

        Map<UUID, List<MessageAttachmentResponse>> loaded = service.load(List.of(messageA, messageB));

        assertThat(loaded.get(messageA)).extracting(MessageAttachmentResponse::mediaId).containsExactly(a1.getId(), a2.getId());
        assertThat(loaded.get(messageB)).extracting(MessageAttachmentResponse::mediaId).containsExactly(b1.getId());
    }

    @Test
    void responseUsesOptimizedUrlWhenThereIsOne() {
        MediaAsset image = asset(senderId, MediaStatus.READY);
        image.setOriginalUrl("https://cdn/original.jpg");
        image.setOptimizedUrl("https://cdn/f_auto/original.jpg");
        image.setPublicId("projectx/users/u/image/f-messages/" + image.getId());
        image.setWidth(800);
        image.setHeight(600);

        MessageAttachmentResponse response = service.toResponse(image);

        assertThat(response.url()).isEqualTo("https://cdn/f_auto/original.jpg");
        assertThat(response.thumbnailUrl())
                .startsWith("https://res.cloudinary.com/test-cloud/image/upload/")
                .contains("w_480")
                .endsWith(image.getPublicId());
        assertThat(response.kind()).isEqualTo(MediaKind.IMAGE);
        assertThat(response.width()).isEqualTo(800);
    }

    @Test
    void attachLinksFilesAndReturnsThemInOrder() {
        UUID messageId = UUID.randomUUID();
        MediaAsset first = asset(senderId, MediaStatus.READY);
        MediaAsset second = asset(senderId, MediaStatus.READY);

        List<MessageAttachmentResponse> attached = service.attach(messageId, List.of(first, second));

        org.mockito.Mockito.verify(mediaAssetUsageService).replace(
                MediaEntityType.MESSAGE, messageId, MediaUsageType.MESSAGE_ATTACHMENT, List.of(first, second));
        assertThat(attached).extracting(MessageAttachmentResponse::mediaId).containsExactly(first.getId(), second.getId());
    }

    private static MediaAsset asset(UUID ownerId, MediaStatus status) {
        MediaAsset asset = new MediaAsset();
        asset.setId(UUID.randomUUID());
        asset.setOwnerId(ownerId);
        asset.setKind(MediaKind.IMAGE);
        asset.setStatus(status);
        return asset;
    }

    private static MediaAssetUsage usage(UUID messageId, MediaAsset asset) {
        MediaAssetUsage usage = new MediaAssetUsage();
        usage.setEntityId(messageId);
        usage.setMediaAsset(asset);
        return usage;
    }
}
