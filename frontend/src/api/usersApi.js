// filters: {keyword, status, role}。空文字の条件では絞り込まない
export async function getUsers(page = 0, size = 10, filters = {}) {
    const params = new URLSearchParams({page, size, ...filters});
    const response = await fetch(`/api/user/list?${params}`, {
            method: "GET",
            credentials: "include",
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to fetch users.")
    }

    return data;
}

// 選べるロールの一覧（{name, displayName}）
export async function getRoles() {
    const response = await fetch("/api/user/roles", {credentials: "include"});

    if (!response.ok) throw new Error("Failed to fetch roles.");

    return response.json();
}

// role: ロール名（ADMIN など）。更新後のユーザーを返す
export async function changeUserRole(id, role) {
    const response = await fetch(`/api/user/${id}/role`, {
            method: "PUT",
            credentials: "include",
            headers: {"Content-Type": "application/json"},
            body: JSON.stringify({role}),
    });

    if (!response.ok) {
        const error = new Error("Failed to change the role.");
        error.status = response.status;
        throw error;
    }

    return response.json();
}

// action: "enable" | "reject" | "restore" | "lock" | "unlock"。更新後のユーザーを返す
export async function changeUserStatus(id, action) {
    const response = await fetch(`/api/user/${id}/${action}`, {
            method: "POST",
            credentials: "include",
    });

    if (!response.ok) {
        const error = new Error("Failed to change the user status.");
        error.status = response.status;
        throw error;
    }

    return response.json();
}
