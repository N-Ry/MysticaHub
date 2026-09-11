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
