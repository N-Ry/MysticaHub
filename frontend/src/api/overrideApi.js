const BASE_URL = "/api/server/overrides";

// nginx の上限（100MB）より小さく分けて送る
const PIECE_SIZE = 16 * 1024 * 1024;
const MAX_ATTEMPTS = 4;

async function request(path = "", options = {}) {
    const response = await fetch(`${BASE_URL}${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "World override request failed");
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

export async function fetchOverrides() {
    return (await request()).json();
}

/** @param override {title, comment, size}（size は送る ZIP のバイト数） */
export async function createOverride(override) {
    return (await postJson("", override)).json();
}

/** ZIP を分割して送る。通信が途切れても、同じ位置から送り直す */
export async function uploadOverrideFile(id, file, {signal, onProgress}) {
    for (let offset = 0; offset < file.size; offset += PIECE_SIZE) {
        const piece = file.slice(offset, offset + PIECE_SIZE);
        await uploadPiece(id, offset, piece, signal);
        onProgress(Math.min(offset + PIECE_SIZE, file.size) / file.size);
    }
}

async function uploadPiece(id, offset, piece, signal) {
    for (let attempt = 1; ; attempt++) {
        try {
            await request(`/${id}/file?offset=${offset}`, {
                method: "PUT",
                headers: {"Content-Type": "application/octet-stream"},
                body: piece,
                signal,
            });
            return;
        } catch (error) {
            // 4xx は送り直しても結果が変わらない
            const isTemporary = !error.status || error.status >= 500;
            if (signal.aborted || !isTemporary || attempt === MAX_ATTEMPTS) throw error;
            await new Promise((resolve) => setTimeout(resolve, 1000 * attempt));
        }
    }
}

export async function submitOverride(id) {
    await request(`/${id}/submit`, {method: "POST"});
}

export const getOverrideFileUrl = (id) => `${BASE_URL}/${id}/file`;

export async function cancelOverride(id) {
    await request(`/${id}`, {method: "DELETE"});
}

export async function reviewOverride(id, approve, comment) {
    await postJson(`/${id}/review`, {approve, comment});
}

/** @param worldName 確認のために入力してもらった、サーバーのワールドの名前 */
export async function applyOverride(id, worldName) {
    await postJson(`/${id}/apply`, {worldName});
}
