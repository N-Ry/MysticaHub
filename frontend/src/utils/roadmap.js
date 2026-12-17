import {PREVIEWABLE_EXTENSIONS} from "./fileType.js";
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

export const MAX_EXTENSIONS = 20; // バックエンドの RoadmapFileType と揃える

/** MultiSelectForm で使う {value, label} 形式 */
export const toExtensionOption = (extension) => ({value: extension, label: extension});

// 選択肢に最初から出す拡張子。ほかの拡張子も、入力して指定できる
export const EXTENSION_OPTIONS = PREVIEWABLE_EXTENSIONS.split(",")
    .map((extension) => toExtensionOption(extension.slice(1)));

/** 使える拡張子か。allowedExtensions が空なら制限しない。バックエンドの RoadmapFileType と同じ判定 */
export function isExtensionAllowed(fileName, allowedExtensions) {
    return allowedExtensions.length === 0
        || fileName.includes(".") && allowedExtensions.includes(fileName.split(".").pop().toLowerCase());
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

/** 入力のファイルの条件を 1 行で表す。t は useI18n のもの */
export const describeInput = ({tags, extensions}, t) =>
    [...tags, ...extensions.map((extension) => `.${extension}`)].join(", ") || t("roadmap.anyFile");

/** すべての入力で、ファイルの数が揃っているか */
export const isFilled = ({inputs}) => inputs.every(({count, fileIds}) =>
    count === null ? fileIds.length > 0 : fileIds.length === count);

/** node が出すファイルが、必ず input の条件を満たすか。バックエンドの RoadmapScriptInput.accepts と同じ判定 */
function canProvide(node, input) {
    const extensions = node.allowedExtensions;

    return (node.type === "TASK" || node.type === "SCRIPT")
        && input.tags.every((tag) => node.requiredTags.includes(tag))
        && (input.extensions.length === 0
            || extensions.length > 0 && extensions.every((extension) => input.extensions.includes(extension)));
}

/**
 * source の次に target を置けない理由の翻訳キー。置ける場合は null。バックエンドの RoadmapService.addEdge と同じ判定。
 * inputId は、target に入力があるときにつなぐ入力
 */
export function getConnectionProblem({nodes, edges, completionNodeId}, sourceId, targetId, inputId) {
    if (sourceId === completionNodeId) return "roadmap.completionEnd";
    if (wouldLoop(edges, sourceId, targetId)) return "roadmap.cycle";

    const target = nodes.find(({id}) => id === targetId);
    // 入力が無いマイルストーンには、どの項目もつなげる
    if (!target || target.type !== "SCRIPT" && target.inputs.length === 0) return null;

    const source = nodes.find(({id}) => id === sourceId);
    const input = target.inputs.find(({id}) => id === inputId);
    if (!source || !input || !canProvide(source, input)) return "roadmap.inputMismatch";

    const others = edges.filter((edge) => edge.inputId === inputId && edge.sourceId !== sourceId);
    return input.count !== null && others.length >= input.count ? "roadmap.inputFull" : null;
}
