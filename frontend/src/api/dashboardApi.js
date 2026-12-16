async function request(path = "") {
    const response = await fetch(`/api/dashboard${path}`, {credentials: "include"});

    if (!response.ok) {
        const error = new Error("Dashboard request failed");
        // エラー表示側で判別できるように status を付与する
        error.status = response.status;
        throw error;
    }

    return response.json();
}

export const getDashboard = () => request();

/** 直近 1 年の日ごとの件数と、最新の動き */
export const getActivity = () => request("/activity");

/** date は "2026-12-01" の形式 */
export const getActivityOfDay = (date) => request(`/activity/${date}`);
