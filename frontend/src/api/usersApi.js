export async function getUsers(page = 0, size = 10) {
    const response = await fetch(`/api/user/list?page=${page}&size=${size}`, {
            method: "GET",
            credentials: "include",
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to fetch users.")
    }

    return data;
}

// action: "enable" | "lock" | "unlock"。更新後のユーザーを返す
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
