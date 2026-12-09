package com.bm.video.domain.repository;

import com.bm.video.domain.model.job.SliceTask;
import com.bm.video.domain.model.job.TranscodeJob;

import java.util.List;
import java.util.Optional;

public interface TranscodeJobRepository {

    void save(TranscodeJob job);

    Optional<TranscodeJob> findById(String jobId);

    List<TranscodeJob> findAll(int limit);

    /**
     * 原子插入切片任务；(job_id, rendition_id) 已存在时返回 false。
     * 这是跨节点「同一视频不重复切片」的最终防线。
     */
    boolean insertSliceTaskIfAbsent(SliceTask task);

    void updateSliceTask(SliceTask task);

    List<SliceTask> findSliceTasks(String jobId);
}
