export async function getUsers(
    page = 0,
    size = 10
) {

    const response = await fetch(
        `/api/user/list?page=${page}&size=${size}`,
        {
            method: "GET",
            credentials: "include",
        }
    );

    if (!response.ok) {
        throw new Error(
            "ユーザー一覧の取得に失敗しました"
        );
    }

    return response.json();
}
