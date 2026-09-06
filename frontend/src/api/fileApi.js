
export const uploadFile = async (file, settings) => {
    const formData = new FormData();

    formData.append("file", file);

    const metadata = {
        name: settings.name,
        projectId: settings.projectId,
        version: settings.version,
        tags: settings.tags.join(","),
        comment: settings.comment,
        isPublic: settings.isPublic
    }

    formData.append(
        "meta",
        new Blob([JSON.stringify(metadata)], { type: "application/json" })
    );

    //TODO 認証方式（JWT等）が確定した場合は、ここにAuthorizationヘッダーを追加
    const response = await fetch(`/api/storage/upload`, {
        method: "POST",
        body: formData,
        credentials: "include",
    });

    if (!response.ok) {
        throw new Error(`アップロード失敗: ${response.status} ${response.statusText}`);
    }

    // 成功した場合はJSON等を返す想定（バックエンドの実装に合わせる）
    return await response.json().catch(() => ({}));
};

export const getFiles = async (
    page = 1,
    size = 10,
    query = "",
    filter = null,
    sortBy = "id",
    direction = "DESC"
) => {
    const apiPage = page - 1;

    const params = new URLSearchParams({
        page: apiPage,
        size: size,
        sortBy: sortBy,
        direction: direction,
    });

    if (query) {
        params.append("query", query);
    }

    if (filter.version) {
        params.append("version", filter.version);
    }
    if (filter.tags && filter.tags.length > 0) {
        const tags = []
        filter.tags.map(tag => tags.push(tag.value))
        params.append("tags", tags.join(",").toString());
    }
    if (filter.project.id) {
        params.append("projectId", filter.project.id);
    }

    console.log(params.toString())

    const response = await fetch(`/api/storage/files?${params.toString()}`, {
        method: "GET",
        headers: {
            "Content-Type": "application/json",
        },
        credentials: "include",
    });

    if (!response.ok) {
        throw new Error(`API error: ${response.status}`);
    }

    return await response.json();
};

export const getSuggestions = async (prefix) => {
    try {
        const response = await fetch(`/api/storage/suggestions?prefix=${encodeURIComponent(prefix)}`, {
            method: "GET",
            credentials: "include"
        });

        if (!response.ok) {
            throw new Error(`API error: ${response.status}`);
        }

        return await response.json();
    } catch (error) {
        console.error("サジェストの取得に失敗しました:", error);
        return [];
    }
};
