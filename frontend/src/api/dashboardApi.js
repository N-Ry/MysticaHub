
export async function getDashboard(){

    const response = await fetch(
        `/api/dashboard`,
        {
            method: "GET",
            credentials: "include",
        }
    );

    if (!response.ok) {
        console.log(response)
        throw new Error(
            "ダッシュボードの取得に失敗しました"
        );
    }

    return response.json();
}
