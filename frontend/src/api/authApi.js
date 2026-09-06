export async function login(email, password) {

    const response = await fetch(
        `/api/auth/login`,
        {
            method: "POST",
            credentials: "include",

            headers: {
                "Content-Type": "application/json",
            },

            body: JSON.stringify({
                email,
                password,
            }),
        }
    );

    if (!response.ok) {
        throw new Error("ログインに失敗しました");
    }

    return response.json();
}


export async function register(
    email,
    password,
    username
) {

    const response = await fetch(
        `/api/auth/register`,
        {
            method: "POST",

            credentials: "include",

            headers: {
                "Content-Type": "application/json",
            },

            body: JSON.stringify({
                email,
                password,
                username,
            }),
        }
    );


    if (!response.ok) {

        if (response.status === 409) {
            throw new Error(
                "このメールアドレスは既に登録されています"
            );
        }

        throw new Error(
            "アカウント登録に失敗しました"
        );
    }


    return response.json();
}


export async function getCurrentUser() {

    const response = await fetch(
        `${API_BASE_URL}/api/auth/me`,
        {
            method: "GET",
            credentials: "include",
        }
    );

    if (!response.ok) {
        return null;
    }

    return response.json();
}


export async function logout() {

    const response = await fetch(
        `${API_BASE_URL}/api/auth/logout`,
        {
            method: "POST",

            credentials: "include",
        }
    );


    if (!response.ok) {
        throw new Error(
            "ログアウトに失敗しました"
        );
    }
}
