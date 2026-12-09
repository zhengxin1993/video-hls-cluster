package com.bm.video.domain.repository;

import com.bm.video.domain.model.asset.VideoAsset;

import java.util.Optional;

public interface VideoAssetRepository {

    /** 原子写入；若历史 assetId 已存在则返回 false，绝不覆盖。 */
    boolean saveIfAbsent(VideoAsset asset);

    Optional<VideoAsset> findById(String assetId);

    Optional<VideoAsset> findByChecksum(String checksum);
}
