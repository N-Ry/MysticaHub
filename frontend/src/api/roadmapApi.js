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

// moveNodes 以外は、どれも更新後のロードマップ全体（{nodes, edges, canEdit}）を返す

export const getRoadmap = (projectId) => request(projectId);

// values: {type, title, description, dueDate, assigneeIds}。position: {x, y}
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

export const addEdge = (projectId, sourceId, targetId) =>
    request(projectId, "/edges", "POST", {sourceId, targetId});

export const deleteEdge = (projectId, edgeId) => request(projectId, `/edges/${edgeId}`, "DELETE");
