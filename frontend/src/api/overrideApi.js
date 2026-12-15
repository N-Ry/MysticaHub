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

/**
 * ZIP を分割して送る。通信が途切れても、同じ位置から送り直す。
 * @param source worldSource.js で作ったもの
 */
export async function uploadOverrideFile(id, source, {signal, onProgress}) {
    let offset = 0;
    for await (const piece of toPieces(source.read())) {
        await uploadPiece(id, offset, piece, signal);
        offset += piece.size;
        onProgress(offset / source.size);
    }
}

/** 大きさがばらばらの中身を、PIECE_SIZE ずつにまとめ直す */
async function* toPieces(parts) {
    let buffered = new Blob();
    let waiting = [];
    let waitingSize = 0;

    for await (const part of parts) {
        waiting.push(part);
        waitingSize += part.size ?? part.length;
        if (buffered.size + waitingSize < PIECE_SIZE) continue;

        buffered = new Blob([buffered, ...waiting]);
        waiting = [];
        waitingSize = 0;
        while (buffered.size >= PIECE_SIZE) {
            yield buffered.slice(0, PIECE_SIZE);
            buffered = buffered.slice(PIECE_SIZE);
        }
    }

    buffered = new Blob([buffered, ...waiting]);
    if (buffered.size > 0) yield buffered;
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

/**
 * @param worldName 確認のために入力してもらった、サーバーのワールドの名前
 * @param acceptedDataVersion 版の違いを確認した場合の、そのとき表示していたサーバーの版
 */
export async function applyOverride(id, worldName, acceptedDataVersion) {
    await postJson(`/${id}/apply`, {worldName, acceptedDataVersion});
}
