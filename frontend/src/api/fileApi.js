
export const uploadFile = async (file, settings) => {
    const formData = new FormData();

    formData.append("file", file);

    const metadata = {
        name: settings.name,
        projectId: settings.projectId,
        version: settings.version,
        // tags は react-select の {value, label} 形式
        tags: settings.tags.map((tag) => tag.value).join(","),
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

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to upload the file.")
    }

    return data;
};

/** 絞り込みで選べる投稿者。自分が閲覧できるファイルの投稿者だけが返る */
export const getUploaders = async () => {
    const response = await fetch("/api/storage/uploaders", {
        credentials: "include",
    });

    if (!response.ok) {
        throw new Error("Failed to fetch uploaders.");
    }

    return response.json();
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
    if (filter.uploader) {
        params.append("uploader", filter.uploader);
    }
    if (filter.projectId) {
        params.append("projectId", filter.projectId);
    }
    if (filter.tags && filter.tags.length > 0) {
        const tags = []
        filter.tags.map(tag => tags.push(tag.value))
        params.append("tags", tags.join(",").toString());
    }

    const response = await fetch(`/api/storage/files?${params.toString()}`, {
        method: "GET",
        headers: {
            "Content-Type": "application/json",
        },
        credentials: "include",
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to fetch files.")
    }

    return data;
};

// エラー表示側（getFriendlyErrorMessage）で判別できるように status を付与する
function createHttpError(response, message) {
    const error = new Error(message);
    error.status = response.status;
    return error;
}

export const getFile = async (id, signal) => {
    const response = await fetch(`/api/storage/files/${id}`, {
        method: "GET",
        credentials: "include",
        signal,
    });

    // 404 等は本文が空のため、JSON として読む前に判定する
    if (!response.ok) {
        throw createHttpError(response, "Failed to fetch the file.");
    }

    return response.json();
};

export const updateFile = async (id, {name, tags, version, isPublic, comment}) => {
    const response = await fetch(`/api/storage/files/${id}`, {
        method: "PUT",
        headers: {
            "Content-Type": "application/json",
        },
        credentials: "include",
        body: JSON.stringify({name, tags, version, isPublic, comment}),
    });

    if (!response.ok) {
        throw createHttpError(response, "Failed to update the file.");
    }

    return response.json();
};

export const deleteFile = async (id) => {
    const response = await fetch(`/api/storage/${id}`, {
        method: "DELETE",
        credentials: "include",
    });

    if (!response.ok) {
        throw createHttpError(response, "Failed to delete the file.");
    }
};

export const downloadFile = async (id, signal) => {
    const response = await fetch(`/api/storage/download/${id}`, {
        method: "GET",
        credentials: "include",
        signal,
    });

    if (!response.ok) {
        throw createHttpError(response, "Failed to download the file.");
    }

    return response.blob();
};

/** 同じファイルの版の一覧（新しい版から）と、新しい版を投稿できるか */
export const getFileVersions = async (id, signal) => {
    const response = await fetch(`/api/storage/files/${id}/versions`, {
        method: "GET",
        credentials: "include",
        signal,
    });

    if (!response.ok) {
        throw createHttpError(response, "Failed to fetch the file versions.");
    }

    return response.json();
};

/** 既存のファイルに新しい版を投稿する。プロジェクト・タグ・公開設定はサーバー側で最新の版から引き継ぐ */
export const addFileVersion = async (id, file, {name, version, comment}) => {
    const formData = new FormData();
    formData.append("file", file);
    formData.append(
        "meta",
        new Blob([JSON.stringify({name, version, comment})], {type: "application/json"})
    );

    const response = await fetch(`/api/storage/files/${id}/versions`, {
        method: "POST",
        body: formData,
        credentials: "include",
    });

    if (!response.ok) {
        throw createHttpError(response, "Failed to add the file version.");
    }

    return response.json();
};

/** 新しくアップロードするファイルが、既存のファイルの新しい版かもしれないときの候補（新しい版を投稿できるものだけ） */
export const getVersionCandidates = async (name, projectId) => {
    const params = new URLSearchParams({name});
    if (projectId) {
        params.append("projectId", projectId);
    }

    const response = await fetch(`/api/storage/files/version-candidates?${params.toString()}`, {
        credentials: "include",
    });

    if (!response.ok) {
        throw createHttpError(response, "Failed to fetch version candidates.");
    }

    return response.json();
};
