export async function login(email, password) {
    const response = await fetch(`/api/auth/login`, {
            method: "POST",
            credentials: "include",
            headers: {
                "Content-Type": "application/json",
            },
            body: JSON.stringify({
                email,
                password,
            }),
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to login.")
    }

    return data;
}


export async function register(email, password, displayName, username) {
    const response = await fetch(`/api/auth/register`, {
            method: "POST",
            credentials: "include",
            headers: {
                "Content-Type": "application/json",
            },

            body: JSON.stringify(
                {email, password, displayName, username}
            ),
    });

    const data = await response.json();

    if (!response.ok) {
        const error = new Error(data.error || "Failed to register an account.");
        error.status = response.status;
        error.code = data.error;
        throw error;
    }

    return data;
}


// ユーザーネームを作成し、自分の情報を返す。作成した後は変更できない
export function createUsername(username) {
    return sendProfile("POST", "username", {username});
}


// 表示名を変更し、変更後の自分の情報を返す
export function updateDisplayName(displayName) {
    return sendProfile("PUT", "display-name", {displayName});
}


async function sendProfile(method, path, body) {
    const response = await fetch(`/api/auth/me/${path}`, {
            method,
            credentials: "include",
            headers: {
                "Content-Type": "application/json",
            },
            body: JSON.stringify(body),
    });

    const data = await response.json().catch(() => ({}));

    if (!response.ok) {
        const error = new Error(data.error || "Failed to update the profile.");
        error.status = response.status;
        error.code = data.error;
        throw error;
    }

    return data;
}


export async function getCurrentUser() {
    const response = await fetch(`/api/auth/me`, {
            method: "GET",
            credentials: "include",
        }
    );

    const data = await response.json();

    if (!response.ok) {
        return null;
    }

    return data;
}


export async function logout() {
    const response = await fetch(`/api/auth/logout`, {
            method: "POST",
            credentials: "include",
        }
    );

    if (!response.ok) {
        throw new Error("Failed to logout.")
    }
}
