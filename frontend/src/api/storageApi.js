/** サーバーのディスクの使用状況。breakdown は Moderator 以上にだけ返り、それ以外は null */
export async function fetchDiskUsage() {
    const response = await fetch("/api/server/storage", {credentials: "include"});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "Storage request failed");
        // エラー表示側で判別できるように status と code を付与する
        error.status = response.status;
        error.code = body.code;
        throw error;
    }

    return response.json();
}
