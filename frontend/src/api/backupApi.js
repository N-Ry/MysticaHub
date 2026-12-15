async function request(path = "", options = {}) {
    const response = await fetch(`/api/server/backups${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const error = new Error(body.error || "Backup request failed");
        // エラー表示側で判別できるように status と code を付与する
        error.status = response.status;
        error.code = body.code;
        throw error;
    }

    return response;
}

export async function fetchBackups() {
    return (await request()).json();
}

export const getBackupFileUrl = (name) => `/api/server/backups/${encodeURIComponent(name)}/file`;

export async function createBackup() {
    await request("", {method: "POST"});
}

export async function restoreBackup(name) {
    await request(`/${encodeURIComponent(name)}/restore`, {method: "POST"});
}

export async function deleteBackup(name) {
    await request(`/${encodeURIComponent(name)}`, {method: "DELETE"});
}
