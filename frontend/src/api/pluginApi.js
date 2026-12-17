async function request(path = "", options = {}) {
    const response = await fetch(`/api/server/plugins${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "Plugin request failed");
        // エラー表示側で判別できるように status と code を付与する
        error.status = response.status;
        error.code = body.code;
        throw error;
    }

    return response;
}

export async function fetchPlugins() {
    return (await request()).json();
}

export const getPluginFileUrl = (file) => `/api/server/plugins/${encodeURIComponent(file)}/file`;

/** @param file プラグインの jar */
export async function addPlugin(file) {
    const body = new FormData();
    body.append("file", file);
    await request("", {method: "POST", body});
}

/** @param withData plugins/プラグイン名 のフォルダも消す（サーバーの停止中のみ） */
export async function deletePlugin(file, withData) {
    await request(`/${encodeURIComponent(file)}?withData=${withData}`, {method: "DELETE"});
}
