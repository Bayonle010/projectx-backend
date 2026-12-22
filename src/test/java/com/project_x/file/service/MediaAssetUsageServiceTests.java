package com.project_x.file.service;

import com.project_x.file.MediaEntityType;
import com.project_x.file.MediaUsageType;
import com.project_x.file.entity.MediaAsset;
import com.project_x.file.entity.MediaAssetUsage;
import com.project_x.file.repository.MediaAssetUsageRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class MediaAssetUsageServiceTests {

    @Test
    void replaceRemovesOldUsageAndRegistersDistinctAssets() {
        MediaAssetUsageRepository repository = mock(MediaAssetUsageRepository.class);
        MediaAssetUsageService service = new MediaAssetUsageService(repository);
        UUID listingId = UUID.randomUUID();
        MediaAsset image = new MediaAsset();
        image.setId(UUID.randomUUID());

        service.replace(MediaEntityType.LISTING, listingId, MediaUsageType.IMAGE,
                List.of(image, image));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MediaAssetUsage>> usages = ArgumentCaptor.forClass(List.class);
        InOrder replacementOrder = inOrder(repository);
        replacementOrder.verify(repository).deleteByEntityTypeAndEntityIdAndUsageType(
                MediaEntityType.LISTING, listingId, MediaUsageType.IMAGE);
        replacementOrder.verify(repository).saveAll(usages.capture());
        assertEquals(1, usages.getValue().size());
        assertEquals(image.getId(), usages.getValue().getFirst().getMediaAsset().getId());
    }

    @Test
    void replaceNumbersAssetsInTheOrderGiven() {
        MediaAssetUsageRepository repository = mock(MediaAssetUsageRepository.class);
        MediaAssetUsageService service = new MediaAssetUsageService(repository);
        MediaAsset first = new MediaAsset();
        first.setId(UUID.randomUUID());
        MediaAsset second = new MediaAsset();
        second.setId(UUID.randomUUID());

        service.replace(MediaEntityType.MESSAGE, UUID.randomUUID(), MediaUsageType.MESSAGE_ATTACHMENT,
                List.of(second, first));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MediaAssetUsage>> usages = ArgumentCaptor.forClass(List.class);
        org.mockito.Mockito.verify(repository).saveAll(usages.capture());
        assertEquals(second.getId(), usages.getValue().get(0).getMediaAsset().getId());
        assertEquals(0, usages.getValue().get(0).getPosition());
        assertEquals(first.getId(), usages.getValue().get(1).getMediaAsset().getId());
        assertEquals(1, usages.getValue().get(1).getPosition());
    }
}
