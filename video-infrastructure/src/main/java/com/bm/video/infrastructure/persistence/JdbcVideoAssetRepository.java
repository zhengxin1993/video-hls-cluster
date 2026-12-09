package com.bm.video.infrastructure.persistence;

import com.bm.video.domain.model.asset.VideoAsset;
import com.bm.video.domain.repository.VideoAssetRepository;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

public final class JdbcVideoAssetRepository implements VideoAssetRepository {

    private final JdbcTemplate jdbc;
    private final SqlDialect dialect;

    public JdbcVideoAssetRepository(JdbcTemplate jdbc, SqlDialect dialect) {
        this.jdbc = jdbc;
        this.dialect = dialect;
    }

    @Override
    public boolean saveIfAbsent(VideoAsset asset) {
        int rows = jdbc.update(dialect.insertIgnore("""
                INSERT INTO video_asset(asset_id, upload_id, object_key, file_name, size,
                                        content_type, checksum, created_at)
                VALUES(?,?,?,?,?,?,?,?)"""),
                asset.assetId(), asset.uploadId(), asset.objectKey(), asset.fileName(), asset.size(),
                asset.contentType(), asset.checksum(), Timestamp.from(asset.createdAt()));
        return rows > 0;
    }

    @Override
    public Optional<VideoAsset> findById(String assetId) {
        List<VideoAsset> rows = jdbc.query("SELECT * FROM video_asset WHERE asset_id=?", this::map, assetId);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<VideoAsset> findByChecksum(String checksum) {
        if (checksum == null || checksum.isBlank()) return Optional.empty();
        List<VideoAsset> rows = jdbc.query("SELECT * FROM video_asset WHERE checksum=? ORDER BY created_at DESC LIMIT 1",
                this::map, checksum);
        return rows.stream().findFirst();
    }

    private VideoAsset map(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new VideoAsset(rs.getString("asset_id"), rs.getString("upload_id"),
                rs.getString("object_key"), rs.getString("file_name"), rs.getLong("size"),
                rs.getString("content_type"), rs.getString("checksum"),
                rs.getTimestamp("created_at") == null ? null : rs.getTimestamp("created_at").toInstant());
    }
}
