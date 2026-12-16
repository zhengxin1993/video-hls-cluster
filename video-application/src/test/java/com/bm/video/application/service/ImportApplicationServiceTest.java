package com.bm.video.application.service;

import org.junit.jupiter.api.Test;

import static com.bm.video.application.service.ImportApplicationService.resolveIds;
import static org.junit.jupiter.api.Assertions.*;

class ImportApplicationServiceTest {

    @Test
    void jobIdDefaultsToAssetId() {
        ImportApplicationService.Ids ids = resolveIds("demo-video-001", null);
        assertEquals("demo-video-001", ids.assetId());
        assertEquals("demo-video-001", ids.jobId());
    }

    @Test
    void jobIdCanBeProvidedAsLongAsItMatches() {
        ImportApplicationService.Ids ids = resolveIds("demo-video-001", "demo-video-001");
        assertEquals("demo-video-001", ids.jobId());
    }

    @Test
    void jobIdCanStandAloneWhenAssetIdOmitted() {
        ImportApplicationService.Ids ids = resolveIds(null, "  demo-video-002  ");
        assertEquals("demo-video-002", ids.assetId());
        assertEquals("demo-video-002", ids.jobId());
    }

    @Test
    void conflictingJobIdIsIgnoredAssetIdWins() {
        ImportApplicationService.Ids ids = resolveIds("asset-1", "asset-2");
        assertEquals("asset-1", ids.assetId());
        assertEquals("asset-1", ids.jobId());
    }

    @Test
    void rejectsMissingOrInvalidIds() {
        assertThrows(IllegalArgumentException.class, () -> resolveIds(null, null));
        assertThrows(IllegalArgumentException.class, () -> resolveIds("bad id", null));
    }
}
