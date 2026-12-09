package com.bm.video.application.service;

import com.bm.video.application.dto.JobView;
import com.bm.video.application.port.ObjectStorage;
import com.bm.video.domain.model.job.TranscodeJob;
import com.bm.video.domain.repository.TranscodeJobRepository;

import java.util.List;

/** 任务查询用例。 */
public final class JobQueryService {

    private final TranscodeJobRepository jobs;
    private final ObjectStorage storage;

    public JobQueryService(TranscodeJobRepository jobs, ObjectStorage storage) {
        this.jobs = jobs;
        this.storage = storage;
    }

    public JobView get(String jobId) {
        TranscodeJob job = jobs.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在: " + jobId));
        return toView(job);
    }

    public List<JobView> list(int limit) {
        return jobs.findAll(limit).stream().map(this::toView).toList();
    }

    public List<com.bm.video.domain.model.job.OutputArtifact> outputs(String jobId) {
        return jobs.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在: " + jobId))
                .outputs();
    }

    private JobView toView(TranscodeJob job) {
        String key = job.sourceObjectKey();
        String sourceUrl = key == null || key.isBlank() ? null : storage.downloadUrl(key);
        return new JobView(job.jobId(), job.assetId(), job.status().name(), job.errorMessage(),
                job.renditions().size(), job.outputs().size(), sourceUrl, job.createdAt(), job.updatedAt());
    }
}
