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

/** Modrinth でプラグインを探す。サーバーの Minecraft の版で絞り込まれる */
export async function searchCatalog(query, page = 0) {
    const params = new URLSearchParams({query, page: String(page)});
    return (await request(`/catalog/search?${params}`)).json();
}

/** このサーバーで使えるバージョン（新しい順） */
export async function fetchCatalogVersions(projectId) {
    return (await request(`/catalog/projects/${encodeURIComponent(projectId)}/versions`)).json();
}

/** 入れる前に、一緒に入れる必須の依存を調べる */
export async function fetchInstallPlan(versionId) {
    return (await request(`/catalog/versions/${encodeURIComponent(versionId)}/plan`)).json();
}

/** Modrinth から入れたプラグインの更新を探す。jar が変わらなければ、しばらくは前の結果が返る */
export async function checkPluginUpdates() {
    return (await request("/catalog/updates")).json();
}

/** @param versionIds まとめて入れるバージョン。どれかが失敗したら何も入らない */
export async function installFromCatalog(versionIds) {
    await request("/catalog/install", {
        method: "POST",
        headers: {"Content-Type": "application/json"},
        body: JSON.stringify({versionIds}),
    });
}
