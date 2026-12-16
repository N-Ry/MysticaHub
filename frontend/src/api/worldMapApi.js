/** 地図の画面。相対パスでファイルを読むため、末尾の / が要る */
export const WORLD_MAP_URL = "/api/server/bluemap/";

/** 地図を表示できるか確かめる。サーバーの停止中などは status が 503 のエラーになる */
export async function checkWorldMap() {
    const response = await fetch(`${WORLD_MAP_URL}settings.json`, {credentials: "include", cache: "no-store"});

    if (!response.ok) {
        const error = new Error("World map request failed");
        error.status = response.status;
        throw error;
    }
}
