async function createError(response, message) {
    const data = await response.json().catch(() => ({}));
    const error = new Error(message);
    error.status = response.status;
    error.code = data.error;
    return error;
}

export async function getProfile(username) {
    const response = await fetch(`/api/profiles/${encodeURIComponent(username)}`, {
        credentials: "include",
    });

    if (!response.ok) throw await createError(response, "Failed to fetch the profile.");

    return response.json();
}

// 自分のプロフィールだけを変更できる
export async function updateProfile({bio, minecraftName, links, emailPublic}) {
    const response = await fetch("/api/profiles/me", {
        method: "PUT",
        credentials: "include",
        headers: {"Content-Type": "application/json"},
        body: JSON.stringify({bio, minecraftName, links, emailPublic}),
    });

    if (!response.ok) throw await createError(response, "Failed to update the profile.");
}

// 変更後の画像の URL（avatarUrl）を返す
export async function updateAvatar(image) {
    const formData = new FormData();
    formData.append("file", image, "avatar.png");

    const response = await fetch("/api/profiles/me/avatar", {
        method: "PUT",
        credentials: "include",
        body: formData,
    });

    if (!response.ok) throw await createError(response, "Failed to update the avatar.");

    return response.json();
}

export async function deleteAvatar() {
    const response = await fetch("/api/profiles/me/avatar", {
        method: "DELETE",
        credentials: "include",
    });

    if (!response.ok) throw await createError(response, "Failed to delete the avatar.");
}
