package com.project_x.messaging.service;

import com.project_x.core.exception.BadRequestException;
import com.project_x.file.MediaEntityType;
import com.project_x.file.MediaStatus;
import com.project_x.file.MediaUsageType;
import com.project_x.file.entity.MediaAsset;
import com.project_x.file.entity.MediaAssetUsage;
import com.project_x.file.repository.MediaAssetRepository;
import com.project_x.file.service.MediaAssetUsageService;
import com.project_x.file.service.MediaUrls;
import com.project_x.messaging.dto.response.MessageAttachmentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Files in messages, stored as media usages of the message. Uploading is the
 * media module's job; this only checks and links finished uploads.
 */
@Service
@RequiredArgsConstructor
public class MessageAttachmentService {

    private final MediaAssetRepository mediaAssetRepository;
    private final MediaAssetUsageService mediaAssetUsageService;
    private final MediaUrls mediaUrls;

    /**
     * Returns the sender's finished uploads in the order given, or fails if
     * any is missing, someone else's, not ready, or listed twice.
     */
    public List<MediaAsset> requireAttachable(UUID senderId, List<UUID> mediaIds) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return List.of();
        }
        Set<UUID> distinct = new HashSet<>(mediaIds);
        if (distinct.contains(null)) {
            throw new BadRequestException("mediaIds must not contain empty values");
        }
        if (distinct.size() != mediaIds.size()) {
            throw new BadRequestException("Each file can be attached only once");
        }

        Map<UUID, MediaAsset> found = mediaAssetRepository.findAllById(distinct).stream()
                .collect(Collectors.toMap(MediaAsset::getId, Function.identity()));

        List<MediaAsset> assets = new ArrayList<>(mediaIds.size());
        for (UUID mediaId : mediaIds) {
            MediaAsset asset = found.get(mediaId);
            // Someone else's file gets the same answer as a missing one, so ids cannot be probed.
            if (asset == null || !asset.getOwnerId().equals(senderId)) {
                throw new BadRequestException("File " + mediaId + " was not found in your uploads");
            }
            if (asset.getStatus() != MediaStatus.READY) {
                throw new BadRequestException("File " + mediaId + " has not finished uploading");
            }
            assets.add(asset);
        }
        return assets;
    }

    /** Links the files to the message, keeping their order, and returns them as the message will show them. */
    public List<MessageAttachmentResponse> attach(UUID messageId, List<MediaAsset> assets) {
        if (assets.isEmpty()) {
            return List.of();
        }
        mediaAssetUsageService.replace(MediaEntityType.MESSAGE, messageId, MediaUsageType.MESSAGE_ATTACHMENT, assets);
        return assets.stream().map(this::toResponse).toList();
    }

    /** Each message's files in order, in one query. Messages without files are left out. */
    public Map<UUID, List<MessageAttachmentResponse>> load(Collection<UUID> messageIds) {
        Map<UUID, List<MessageAttachmentResponse>> byMessage = new HashMap<>();
        for (MediaAssetUsage usage : mediaAssetUsageService.findWithAssets(
                MediaEntityType.MESSAGE, messageIds, MediaUsageType.MESSAGE_ATTACHMENT)) {
            byMessage.computeIfAbsent(usage.getEntityId(), ignored -> new ArrayList<>())
                    .add(toResponse(usage.getMediaAsset()));
        }
        return byMessage;
    }

    public List<MessageAttachmentResponse> load(UUID messageId) {
        return load(List.of(messageId)).getOrDefault(messageId, List.of());
    }

    MessageAttachmentResponse toResponse(MediaAsset asset) {
        return MessageAttachmentResponse.builder()
                .mediaId(asset.getId())
                .kind(asset.getKind())
                .url(asset.getOptimizedUrl() != null ? asset.getOptimizedUrl() : asset.getOriginalUrl())
                .thumbnailUrl(mediaUrls.thumbnail(asset))
                .fileName(asset.getOriginalFileName())
                .format(asset.getFormat())
                .sizeBytes(asset.getSizeBytes())
                .width(asset.getWidth())
                .height(asset.getHeight())
                .durationSeconds(asset.getDurationSeconds())
                .build();
    }
}
