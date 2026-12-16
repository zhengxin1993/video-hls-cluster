package com.bm.video.application.service;

import com.bm.video.application.dto.*;
import com.bm.video.application.port.ObjectStorage;
import com.bm.video.application.port.StoredPart;
import com.bm.video.domain.model.asset.VideoAsset;
import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.model.upload.UploadPart;
import com.bm.video.domain.model.upload.UploadSession;
import com.bm.video.domain.model.upload.UploadStatus;
import com.bm.video.domain.repository.UploadSessionRepository;
import com.bm.video.domain.repository.VideoAssetRepository;
import com.bm.video.domain.service.BusinessId;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 断点续传用例：init / 分片 / complete / 状态查询。 */
public final class UploadApplicationService {

    private static final DateTimeFormatter DATE_PATH =
            DateTimeFormatter.ofPattern("yyyy/MM/dd").withZone(ZoneOffset.UTC);
    /** S3 multipart 非末片最小 5MB；小于该值的客户端分片走暂存对象聚合模式。 */
    private static final long MIN_S3_PART_BYTES = 5L * 1024 * 1024;

    private final UploadSessionRepository sessions;
    private final VideoAssetRepository assets;
    private final ObjectStorage storage;
    private final ConfigApplicationService configService;

    public UploadApplicationService(UploadSessionRepository sessions, VideoAssetRepository assets,
                                     ObjectStorage storage, ConfigApplicationService configService) {
        this.sessions = sessions;
        this.assets = assets;
        this.storage = storage;
        this.configService = configService;
    }

    public UploadInitResult init(UploadInitCommand cmd) {
        AppConfig config = configService.current();
        com.bm.video.domain.model.config.UploadPolicy policy = config.getUpload();
        String fileName = cmd.fileName() == null ? "" : cmd.fileName();
        String ext = extension(fileName);
        if (!policy.getAllowedExtensions().isEmpty() && !policy.getAllowedExtensions().contains(ext)) {
            throw new IllegalArgumentException("不支持的文件类型: ." + ext);
        }
        if (cmd.fileSize() <= 0 || cmd.fileSize() > policy.getMaxFileSizeMb() * 1024L * 1024L) {
            throw new IllegalArgumentException("文件大小超出限制: " + cmd.fileSize());
        }
        int chunkSizeMb = cmd.chunkSizeMb() == null ? policy.getChunkSizeMb() : cmd.chunkSizeMb();
        if (chunkSizeMb < 1 || chunkSizeMb > 128) {
            throw new IllegalArgumentException("chunkSizeMb 需在 1 ~ 128 之间");
        }
        int chunkSize = chunkSizeMb * 1024 * 1024;
        String requestedAssetId = cmd.assetId() == null || cmd.assetId().isBlank()
                ? null : BusinessId.requireValid(cmd.assetId(), "assetId");
        if (requestedAssetId != null && assets.findById(requestedAssetId).isPresent()) {
            throw new IllegalArgumentException("assetId 已存在: " + requestedAssetId);
        }

        UploadSession session = null;
        boolean resumed = false;
        if (cmd.fileHash() != null && !cmd.fileHash().isBlank()) {
            session = sessions.findResumableByHash(cmd.fileHash(), cmd.fileSize()).orElse(null);
        }
        if (session != null && session.status() != UploadStatus.COMPLETED
                && session.status() != UploadStatus.ABORTED && session.chunkSize() == chunkSize) {
            // 前端预签名直传绕过了后端，进度以 RustFS 实际存在的分片为准
            syncPartsFromStorage(session);
            resumed = true;
        } else {
            String uploadId = UUID.randomUUID().toString();
            session = new UploadSession(uploadId, fileName, cmd.fileSize(), cmd.contentType(),
                    cmd.fileHash(), chunkSize, Instant.now());
            if (staged(session)) {
                session.markUploading();
            } else {
                session.attachStorageUpload(storage.createMultipartUpload(sourceKey(session), session.contentType()));
            }
        }
        if (requestedAssetId != null) session.assignAssetId(requestedAssetId);
        sessions.save(session);
        return new UploadInitResult(session.uploadId(), chunkSize, session.totalChunks(),
                new ArrayList<>(session.parts().keySet()), resumed, presignTickets(session));
    }

    public ChunkUploadResult uploadChunk(String uploadId, int index, byte[] data, String checksum) {
        UploadSession session = require(uploadId);
        if (session.status() == UploadStatus.COMPLETED || session.status() == UploadStatus.ABORTED) {
            throw new IllegalStateException("上传会话已结束: " + session.status());
        }
        if (index < 0 || index >= session.totalChunks()) {
            throw new IllegalArgumentException("chunk index out of range: " + index);
        }
        UploadPart existing = session.parts().get(index);
        if (staged(session)) {
            String key = stagedChunkKey(session, index);
            if (existing != null && checksum != null && checksum.equals(existing.checksum()) && storage.exists(key)) {
                return new ChunkUploadResult(index, existing.etag(), true);
            }
            // 每个小分片先作为独立对象写入 S3，立即持久化，进程重启也不丢
            storage.putObject(key, data, session.contentType());
            UploadPart recorded = session.recordPart(index, "staged-" + index, data.length, checksum);
            sessions.save(session);
            return new ChunkUploadResult(index, recorded.etag(), false);
        }
        if (existing != null && checksum != null && checksum.equals(existing.checksum())) {
            return new ChunkUploadResult(index, existing.etag(), true);
        }
        StoredPart part = storage.uploadPart(sourceKey(session), session.storageUploadId(), index + 1, data);
        UploadPart recorded = session.recordPart(index, part.etag(), data.length, checksum);
        sessions.save(session);
        return new ChunkUploadResult(index, recorded.etag(), false);
    }

    public UploadCompleteResult complete(String uploadId) {
        UploadSession session = require(uploadId);
        if (session.status() == UploadStatus.COMPLETED && session.assetId() != null) {
            VideoAsset asset = assets.findById(session.assetId()).orElseThrow();
            return new UploadCompleteResult(asset.assetId(), asset.objectKey(), asset.size());
        }
        syncPartsFromStorage(session);
        if (!session.isComplete()) {
            throw new IllegalStateException("还有缺失分片: " + session.missingChunks());
        }
        String targetKey = sourceKey(session);
        if (staged(session)) {
            completeFromStagedChunks(session, targetKey);
        } else {
            List<StoredPart> parts = new ArrayList<>();
            for (Map.Entry<Integer, UploadPart> entry : session.parts().entrySet()) {
                parts.add(new StoredPart(entry.getKey() + 1, entry.getValue().etag(), entry.getValue().size()));
            }
            parts.sort(java.util.Comparator.comparingInt(StoredPart::partNumber));
            storage.completeMultipartUpload(targetKey, session.storageUploadId(), parts);
        }

        String assetId = session.assetId() == null ? UUID.randomUUID().toString() : session.assetId();
        if (assets.findById(assetId).isPresent()) {
            throw new IllegalArgumentException("assetId 已存在: " + assetId);
        }
        VideoAsset asset = new VideoAsset(assetId, session.uploadId(), sourceKey(session),
                session.fileName(), session.fileSize(), session.contentType(), session.fileHash(), Instant.now());
        if (!assets.saveIfAbsent(asset)) {
            throw new IllegalArgumentException("assetId 已存在: " + assetId);
        }
        session.markCompleted(assetId);
        sessions.save(session);
        return new UploadCompleteResult(assetId, asset.objectKey(), asset.size());
    }

    public UploadStatusResult status(String uploadId) {
        UploadSession s = require(uploadId);
        syncPartsFromStorage(s);
        return new UploadStatusResult(s.uploadId(), s.status().name(), s.fileSize(), s.totalChunks(),
                new ArrayList<>(s.parts().keySet()), s.assetId(), s.createdAt());
    }

    public void abort(String uploadId) {
        UploadSession s = require(uploadId);
        syncPartsFromStorage(s);
        if (s.status() == UploadStatus.COMPLETED) {
            throw new IllegalStateException("已完成的上传不能撤销");
        }
        if (staged(s)) {
            for (UploadPart part : s.parts().values()) {
                try { storage.deleteObject(stagedChunkKey(s, part.index())); } catch (RuntimeException ignored) { }
            }
        } else if (s.storageUploadId() != null) {
            storage.abortMultipartUpload(sourceKey(s), s.storageUploadId());
        }
        s.markAborted();
        sessions.save(s);
    }

    public UploadSession require(String uploadId) {
        return sessions.findById(uploadId)
                .orElseThrow(() -> new IllegalArgumentException("上传会话不存在: " + uploadId));
    }

    private static boolean staged(UploadSession session) {
        return session.chunkSize() < MIN_S3_PART_BYTES;
    }

    /** 为每个尚未上传的分片生成预签名直传地址；已存在的分片前端会跳过。 */
    private List<UploadTicket> presignTickets(UploadSession session) {
        Duration expiry = Duration.ofSeconds(configService.current().getStorage().getPresignExpirySeconds());
        List<UploadTicket> tickets = new ArrayList<>();
        for (int i = 0; i < session.totalChunks(); i++) {
            if (session.parts().containsKey(i)) continue;
            String url = staged(session)
                    ? storage.presignPutObject(stagedChunkKey(session, i), expiry)
                    : storage.presignUploadPart(sourceKey(session), session.storageUploadId(), i + 1, expiry);
            tickets.add(new UploadTicket(i, url));
        }
        return tickets;
    }

    /** 前端预签名直传不经过 uploadChunk，进度以对象存储中的实际分片为准。 */
    private void syncPartsFromStorage(UploadSession session) {
        if (session.status() == UploadStatus.COMPLETED || session.status() == UploadStatus.ABORTED) return;
        Map<Integer, UploadPart> aligned = new LinkedHashMap<>();
        if (staged(session)) {
            for (int i = 0; i < session.totalChunks(); i++) {
                if (storage.exists(stagedChunkKey(session, i))) {
                    aligned.put(i, new UploadPart(i, "staged-" + i, 0, null, Instant.now()));
                }
            }
        } else if (session.storageUploadId() != null) {
            for (StoredPart part : storage.listParts(sourceKey(session), session.storageUploadId())) {
                int index = part.partNumber() - 1;
                if (index >= 0 && index < session.totalChunks()) {
                    aligned.put(index, new UploadPart(index, part.etag(), part.size(), "remote", Instant.now()));
                }
            }
        }
        session.replaceParts(aligned);
    }

    private static String stagedChunkKey(UploadSession session, int index) {
        return sourceKey(session) + ".parts/" + index;
    }

    /** 小分片已逐片持久化在 S3，这里按顺序聚合成 ≥5MB 的 part 再合并。 */
    private void completeFromStagedChunks(UploadSession session, String targetKey) {
        String multipartId = storage.createMultipartUpload(targetKey, session.contentType());
        List<StoredPart> parts = new ArrayList<>();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int partNo = 1;
        try {
            for (int i = 0; i < session.totalChunks(); i++) {
                try (InputStream in = storage.getObject(stagedChunkKey(session, i))) {
                    buffer.write(in.readAllBytes());
                }
                if (buffer.size() >= MIN_S3_PART_BYTES) {
                    parts.add(storage.uploadPart(targetKey, multipartId, partNo++, buffer.toByteArray()));
                    buffer.reset();
                }
            }
            if (buffer.size() > 0 || parts.isEmpty()) {
                parts.add(storage.uploadPart(targetKey, multipartId, partNo++, buffer.toByteArray()));
            }
            storage.completeMultipartUpload(targetKey, multipartId, parts);
        } catch (IOException | RuntimeException e) {
            try { storage.abortMultipartUpload(targetKey, multipartId); } catch (RuntimeException ignored) { }
            throw new IllegalStateException("聚合并上传小分片失败", e);
        }
        for (int i = 0; i < session.totalChunks(); i++) {
            try { storage.deleteObject(stagedChunkKey(session, i)); } catch (RuntimeException ignored) { }
        }
    }

    private static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String sourceKey(UploadSession session) {
        return "sources/" + DATE_PATH.format(session.createdAt()) + "/"
                + session.uploadId() + "/" + safe(session.fileName());
    }

    private static String safe(String name) {
        return name.replaceAll("[^A-Za-z0-9_.-]", "_");
    }
}
