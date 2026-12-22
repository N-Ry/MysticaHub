async function request(path = "", options = {}) {
    const response = await fetch(`/api/server/version${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "Version request failed");
        // エラー表示側で判別できるように status と code を付与する
        error.status = response.status;
        error.code = body.code;
        throw error;
    }

    return response;
}

/** 今の Minecraft の本体と、切り替えられる Leaf のバージョン */
export async function fetchServerVersion() {
    return (await request()).json();
}

/** 切り替える前に、入っているプラグインがそのバージョンで使えるかを調べる */
export async function fetchVersionPlan(version) {
    return (await request(`/plan?${new URLSearchParams({version})}`)).json();
}

/** @param pluginVersionIds 一緒に入れ替えるプラグインの、Modrinth のバージョン */
export async function switchVersion(version, pluginVersionIds) {
    await request("/switch", {
        method: "POST",
        headers: {"Content-Type": "application/json"},
        body: JSON.stringify({version, pluginVersionIds}),
    });
}

/** 直前の切り替えを取り消す（ワールドも切り替える直前のバックアップに戻る） */
export async function rollbackVersion() {
    await request("/rollback", {method: "POST"});
}

export async function deleteServerJar(file) {
    await request(`/jars/${encodeURIComponent(file)}`, {method: "DELETE"});
}
