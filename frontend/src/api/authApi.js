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


export async function register(email, password, username) {
    const response = await fetch(`/api/auth/register`, {
            method: "POST",
            credentials: "include",
            headers: {
                "Content-Type": "application/json",
            },

            body: JSON.stringify(
                {email, password, username,}
            ),
    });

    const data = await response.json();

    if (!response.ok) {
        if (response.status === 409) {
            throw new Error(data.error || "The e-mail address entered is already registered.");
        }

        throw new Error(data.error || "Failed to register an account.")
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
