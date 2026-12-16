async function request(path = "", options = {}) {
    const response = await fetch(`/api/server/datapacks${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "Data pack request failed");
        // エラー表示側で判別できるように status と code を付与する
        error.status = response.status;
        error.code = body.code;
        throw error;
    }

    return response;
}

export async function fetchDatapacks() {
    return (await request()).json();
}

export const getDatapackFileUrl = (name) => `/api/server/datapacks/${encodeURIComponent(name)}/file`;

export async function setDatapackEnabled(name, enabled) {
    await request(`/${encodeURIComponent(name)}`, {
        method: "PUT",
        headers: {"Content-Type": "application/json"},
        body: JSON.stringify({enabled}),
    });
}

/** @param file データパックの ZIP */
export async function addDatapack(file) {
    const body = new FormData();
    body.append("file", file);
    await request("", {method: "POST", body});
}

export async function deleteDatapack(name) {
    await request(`/${encodeURIComponent(name)}`, {method: "DELETE"});
}
