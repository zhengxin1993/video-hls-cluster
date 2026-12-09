package com.bm.video.app.web;

import com.bm.video.application.dto.JobView;
import com.bm.video.application.service.JobQueryService;
import com.bm.video.domain.model.job.OutputArtifact;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
@Tag(name = "Job", description = "任务状态与产物查询")
public class JobController {

    private final JobQueryService jobs;

    public JobController(JobQueryService jobs) {
        this.jobs = jobs;
    }

    @GetMapping("/{jobId}")
    @Operation(summary = "查询任务状态")
    public JobView get(@PathVariable String jobId) {
        return jobs.get(jobId);
    }

    @GetMapping
    @Operation(summary = "任务列表", description = "按创建时间倒序，limit 默认 50")
    public List<JobView> list(@RequestParam(defaultValue = "50") int limit) {
        return jobs.list(Math.min(500, Math.max(1, limit)));
    }

    @GetMapping("/{jobId}/outputs")
    @Operation(summary = "查询各清晰度的 m3u8 下载地址")
    public List<OutputArtifact> outputs(@PathVariable String jobId) {
        return jobs.outputs(jobId);
    }
}
