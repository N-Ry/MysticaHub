package com.github.n_ry.backend.project.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.project.dto.RoadmapResponse;
import com.github.n_ry.backend.storage.model.FileMetadata;
import com.github.n_ry.backend.storage.service.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * スクリプトの実行。加工とアップロードの間にほかの人の編集を待たせないよう、
 * 開始と終了だけを RoadmapService のトランザクションで記録し、その間はロックを持たない。
 */
@Service
public class RoadmapScriptRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(RoadmapScriptRunner.class);

    private final RoadmapService roadmap;
    private final StorageService storage;

    public RoadmapScriptRunner(RoadmapService roadmap, StorageService storage) {
        this.roadmap = roadmap;
        this.storage = storage;
    }

    /** 加工に失敗してもエラーにせず、失敗を記録したロードマップを返す */
    public RoadmapResponse run(Long projectId, Long nodeId, SecurityUser user) {
        RoadmapService.ScriptJob job = roadmap.startScript(projectId, nodeId, user);
        FileMetadata file;
        try {
            RoadmapScript.Output output = job.script().run(job.inputs());
            file = storage.saveGenerated(
                    toFileName(job.title(), job.script().extension()), output.mimeType(), output.content(),
                    job.version(), job.seriesId(), job.project(), user);
        } catch (Exception e) {
            LOGGER.warn("Roadmap script failed: node {}", nodeId, e);
            return roadmap.failScript(projectId, nodeId, job, user);
        }
        return roadmap.finishScript(projectId, nodeId, job, file, user);
    }

    private static String toFileName(String title, String extension) {
        return title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_") + "." + extension;
    }
}
