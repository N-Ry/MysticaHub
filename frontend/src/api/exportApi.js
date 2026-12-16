async function request(path = "", options = {}) {
    const response = await fetch(`/api/server/exports${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "Export request failed");
        // エラー表示側で判別できるように status と code を付与する
        error.status = response.status;
        error.code = body.code;
        throw error;
    }

    return response.json();
}

export const fetchExports = () => request();

/** 書き出しを始める。終わったら、返ってきた id で受け取れる */
export const startExport = (dimensions) => request("", {
    method: "POST",
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify({dimensions}),
});

export const getExportFileUrl = (id) => `/api/server/exports/${id}/file`;
