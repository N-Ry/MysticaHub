import {isOverdue} from "./project.js";

// バックエンドの RoadmapNode.Type と揃える
export const NODE_TYPE_ICON = {
    TASK: "bi-check2-square",
    MILESTONE: "bi-flag",
    EVENT: "bi-calendar-event",
    SCRIPT: "bi-gear",
};

export const NODE_TYPES = Object.keys(NODE_TYPE_ICON);

// バックエンドの RoadmapScript と揃える
export const SCRIPTS = ["FILE_LIST"];

export const NODE_STATUS_VARIANT = {
    TODO: "neutral",
    IN_PROGRESS: "warning",
    IN_REVIEW: "warning",
    DONE: "success",
};

/** バックエンドの ProjectResponse.progress と同じ数え方 */
export function getProgress(nodes) {
    const tasks = nodes.filter(({type}) => type === "TASK");
    return {total: tasks.length, done: tasks.filter(({status}) => status === "DONE").length};
}

/** ファイルに付いていない必須のタグ。バックエンドの RoadmapDeliverables と同じ判定 */
export function getMissingTags(file, requiredTags) {
    const tags = (file.tags ?? []).map((tag) => tag.toLowerCase());
    return requiredTags.filter((tag) => !tags.includes(tag));
}

/** ロードマップを開き、その項目を選んだ状態にするリンク */
export const getTaskPath = (projectId, nodeId) => `/projects/${projectId}?node=${nodeId}`;

/** イベントの日付は期日ではないため、過ぎても期限切れにしない */
export const isNodeOverdue = (node) => node.type !== "EVENT" && node.status !== "DONE" && isOverdue(node);

/** source の次に target を置くと循環するか。バックエンドの RoadmapGraph.wouldLoop と同じ判定 */
export function wouldLoop(edges, sourceId, targetId) {
    const remaining = [sourceId];
    const visited = new Set();

    while (remaining.length > 0) {
        const id = remaining.pop();
        if (id === targetId) return true;
        if (visited.has(id)) continue;

        visited.add(id);
        edges.forEach((edge) => {
            if (edge.targetId === id) remaining.push(edge.sourceId);
        });
    }
    return false;
}
