const BASE_URL = "/api/server/changes";

async function request(path = "", options = {}) {
    const response = await fetch(`${BASE_URL}${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "World change request failed");
        // エラー表示側で判別できるように status と code を付与する
        error.status = response.status;
        error.code = body.code;
        throw error;
    }

    return response;
}

const postJson = (path, body) => request(path, {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify(body),
});

export async function fetchChanges() {
    return (await request()).json();
}

/** @returns {tiles: [{x, z, version}], spawn: {x, z} | null} */
export async function fetchMap(dimension) {
    const response = await fetch(`/api/server/map/${dimension}`, {credentials: "include"});
    if (!response.ok) {
        const error = new Error("Failed to load map");
        error.status = response.status;
        throw error;
    }
    return response.json();
}

/** version は地形が変わると変わる。古い画像がブラウザに残っていても使われない */
export const getMapTileUrl = (dimension, {x, z, version}) =>
    `/api/server/map/${dimension}/tile?x=${x}&z=${z}&v=${version}`;

/** @param change {title, dimension, x1, z1, x2, z2}（座標はブロック単位） */
export async function createChange(change) {
    return (await postJson("", change)).json();
}

export async function cancelChange(id) {
    await request(`/${id}`, {method: "DELETE"});
}

export async function startSnapshot(id) {
    await request(`/${id}/snapshot`, {method: "POST"});
}

export const getSnapshotUrl = (id) => `${BASE_URL}/${id}/snapshot`;

export const getChangeImageUrl = (id, name) => `${BASE_URL}/${id}/images/${encodeURIComponent(name)}`;

/** @param name before / after / changes。申請し直すと中身が変わるため、申請日時を URL に含める */
export const getChangePreviewUrl = ({id, submittedAt}, name) =>
    `${BASE_URL}/${id}/preview/${name}?v=${encodeURIComponent(submittedAt)}`;

export async function clearUpload(id) {
    await request(`/${id}/regions`, {method: "DELETE"});
}

export async function uploadRegion(id, {kind, x, z, file}) {
    await request(`/${id}/regions/${kind}?x=${x}&z=${z}`, {
        method: "PUT",
        headers: {"Content-Type": "application/octet-stream"},
        body: file,
    });
}

export async function uploadChangeImage(id, file) {
    const body = new FormData();
    body.append("file", file);
    await request(`/${id}/images`, {method: "POST", body});
}

export async function submitChange(id, comment) {
    await postJson(`/${id}/submit`, {comment});
}

export async function recheckChange(id) {
    await request(`/${id}/check`, {method: "POST"});
}

export async function reviewChange(id, approve, comment) {
    await postJson(`/${id}/review`, {approve, comment});
}

export async function mergeChanges(ids) {
    await postJson("/merge", {ids});
}

export async function revertChange(id) {
    await request(`/${id}/revert`, {method: "POST"});
}
