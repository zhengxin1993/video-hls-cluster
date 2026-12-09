package com.bm.video.domain;

import com.bm.video.domain.model.upload.UploadSession;
import com.bm.video.domain.service.BusinessId;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class BusinessIdTest {

    @Test
    void acceptsSafeCustomIdAndTrimsSpaces() {
        assertEquals("demo-video_001", BusinessId.requireValid("  demo-video_001  ", "assetId"));
    }

    @Test
    void rejectsBlankUnsafeOrDotPaths() {
        assertThrows(IllegalArgumentException.class, () -> BusinessId.requireValid(null, "assetId"));
        assertThrows(IllegalArgumentException.class, () -> BusinessId.requireValid("   ", "assetId"));
        assertThrows(IllegalArgumentException.class, () -> BusinessId.requireValid("../evil", "jobId"));
        assertThrows(IllegalArgumentException.class, () -> BusinessId.requireValid("..", "jobId"));
        assertThrows(IllegalArgumentException.class, () -> BusinessId.requireValid("bad id", "jobId"));
    }

    @Test
    void uploadSessionKeepsCustomAssetId() {
        UploadSession session = new UploadSession("upload-1", "demo.mp4", 1024,
                "video/mp4", "hash", 1024, Instant.now());
        session.assignAssetId("demo-001");
        assertEquals("demo-001", session.assetId());

        assertThrows(IllegalArgumentException.class, () -> session.assignAssetId("other-002"));
    }
}
