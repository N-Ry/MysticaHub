async function request(projectId, path = "", method = "GET", body) {
    const response = await fetch(`/api/projects/${projectId}/roadmap${path}`, {
        method,
        credentials: "include",
        ...(body && {headers: {"Content-Type": "application/json"}, body: JSON.stringify(body)}),
    });

    if (!response.ok) {
        // エラー表示側（getFriendlyErrorMessage）で判別できるように status を付与する
        const error = new Error("Roadmap request failed");
        error.status = response.status;
        throw error;
    }

    return response.status === 204 ? null : response.json();
}

// moveNodes 以外は、どれも更新後のロードマップ全体（{nodes, edges, completionNodeId, projectStatus, canEdit}）を返す

export const getRoadmap = (projectId) => request(projectId);

// values: {type, title, description, dueDate, assigneeIds, requiredTags, allowedExtensions, script, inputs}。position: {x, y}
// inputs: [{id, name, tags, extensions, count}]。新しい入力では id を、任意の数では count を null にする
export const addNode = (projectId, values, position) =>
    request(projectId, "/nodes", "POST", {...values, position});

/** version には編集を始めたときの値を渡す。ほかの人が先に変更していたら 409 になる */
export const updateNode = (projectId, nodeId, values, version) =>
    request(projectId, `/nodes/${nodeId}`, "PUT", {...values, version});

export const deleteNode = (projectId, nodeId) => request(projectId, `/nodes/${nodeId}`, "DELETE");

// positions: [{id, x, y}]
export const moveNodes = (projectId, positions) => request(projectId, "/positions", "PUT", positions);

export const changeNodeStatus = (projectId, nodeId, status) =>
    request(projectId, `/nodes/${nodeId}/status`, "PUT", {status});

export const addDeliverable = (projectId, nodeId, fileId) =>
    request(projectId, `/nodes/${nodeId}/deliverables`, "POST", {fileId});

export const removeDeliverable = (projectId, nodeId, deliverableId) =>
    request(projectId, `/nodes/${nodeId}/deliverables/${deliverableId}`, "DELETE");

export const submitTask = (projectId, nodeId) => request(projectId, `/nodes/${nodeId}/submit`, "POST");

export const withdrawTask = (projectId, nodeId) => request(projectId, `/nodes/${nodeId}/withdraw`, "POST");

/** review: {approved, comment}。確認した提出と違う内容を承認しないよう、その node の submittedAt も送る */
export const reviewTask = (projectId, node, review) =>
    request(projectId, `/nodes/${node.id}/review`, "POST", {...review, submittedAt: node.submittedAt});

export const reopenTask = (projectId, nodeId) => request(projectId, `/nodes/${nodeId}/reopen`, "POST");

/** 加工に失敗したときも成功として返り、その node の script.failed が true になる */
export const runScript = (projectId, nodeId) => request(projectId, `/nodes/${nodeId}/run`, "POST");

/** 完了すると、プロジェクトも完了になる項目を決める。nodeId が null なら、決めていない状態に戻す */
export const setCompletionNode = (projectId, nodeId) => request(projectId, "/completion", "PUT", {nodeId});

/** inputId は、つなぐ先に入力があるときだけ渡す。すでに別の入力につながっていれば、そこから移る */
export const addEdge = (projectId, sourceId, targetId, inputId = null) =>
    request(projectId, "/edges", "POST", {sourceId, targetId, inputId});

export const deleteEdge = (projectId, edgeId) => request(projectId, `/edges/${edgeId}`, "DELETE");
