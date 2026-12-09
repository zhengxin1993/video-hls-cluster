package com.bm.video.domain;

import com.bm.video.domain.service.FfmpegThreadAllocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FfmpegThreadAllocationTest {

    @Test
    void autoSplitsCpuAcrossOuterConcurrency() {
        FfmpegThreadAllocation allocation = FfmpegThreadAllocation.calculate(
                32, 4, 2, "auto", 0, 0, 100);

        assertEquals(32, allocation.availableCpu());
        assertEquals(8, allocation.outerConcurrency());
        assertEquals(4, allocation.threadsPerProcess());
        assertEquals(32, allocation.totalFfmpegThreads());
        assertFalse(allocation.oversubscribed());
    }

    @Test
    void autoRespectsCpuRatioAndReserve() {
        FfmpegThreadAllocation allocation = FfmpegThreadAllocation.calculate(
                32, 4, 2, "auto", 0, 1, 50);

        assertEquals(31, allocation.usableCpu());
        assertEquals(1, allocation.threadsPerProcess());
        assertEquals(8, allocation.totalFfmpegThreads());
    }

    @Test
    void fixedModeUsesConfiguredThreads() {
        FfmpegThreadAllocation allocation = FfmpegThreadAllocation.calculate(
                8, 2, 1, "fixed", 6, 1, 100);

        assertTrue(allocation.fixed());
        assertEquals(6, allocation.threadsPerProcess());
        assertEquals(12, allocation.totalFfmpegThreads());
        assertTrue(allocation.oversubscribed());
    }

    @Test
    void keepsAtLeastOneThreadWhenOuterConcurrencyExceedsCpu() {
        FfmpegThreadAllocation allocation = FfmpegThreadAllocation.calculate(
                4, 8, 2, "AUTO", 0, 0, 100);

        assertEquals(16, allocation.outerConcurrency());
        assertEquals(1, allocation.threadsPerProcess());
        assertTrue(allocation.oversubscribed());
    }
}
