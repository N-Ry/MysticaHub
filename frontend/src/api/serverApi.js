export async function runServer() {
    const response = await fetch(`/api/server/start`, {
        method: 'POST',
        credentials: "include",
        headers: {
            'Content-Type': 'application/json',
        },
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to start server.")
    }

    return data;
}

export async function stopServer() {
    const response = await fetch(`/api/server/stop`, {
        method: 'POST',
        credentials: "include",
        headers: {
            'Content-Type': 'application/json',
        },
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to stop server");
    }

    return data;
}

export async function sendCommand(command) {
    const response = await fetch(`/api/server/command`, {
        method: 'POST',
        credentials: "include",
        headers: {
            'Content-Type': 'application/json',
        },
        body: JSON.stringify({ command }),
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to send command');
    }

    return data;
}

export async function fetchServerStatus() {
    const response = await fetch(`/api/server/status`, {
        method: 'GET',
        credentials: "include",
        headers: {
            'Content-Type': 'application/json',
        },
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to fetch server status');
    }

    return data;
}

export async function fetchServerLogs() {
    const response = await fetch('/api/server/logs', {
        method: "GET",
        credentials: "include",
        headers: {
            "Content-Type": "application/json"
        },
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to fetch server logs');
    }

    return data;
}

export async function fetchServerMetrics() {
    const response = await fetch(`/api/server/metrics`, {
        method: 'GET',
        credentials: "include",
        headers: {
            'Content-Type': 'application/json',
        },
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to fetch server metrics');
    }

    return data;
}

export async function fetchFiles(path = '') {
    const response = await fetch(`/api/server/files?path=${encodeURIComponent(path)}`, {
        credentials: 'include'
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to fetch files');
    }

    return data;
}

export async function fetchFileContent(path) {
    const response = await fetch(`/api/server/files/content?path=${encodeURIComponent(path)}`, {
        credentials: 'include'
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to fetch file contents');
    }

    return data.content;
}

export async function saveFileContent(path, content) {
    const response = await fetch(`/api/server/files/content?path=${encodeURIComponent(path)}`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ content })
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to save file content');
    }

    return data;
}

export function getDownloadUrl(path) {
    return `/api/server/files/download?path=${encodeURIComponent(path)}`;
}

export async function uploadFile(path, file) {
    const formData = new FormData();
    formData.append('file', file);

    const response = await fetch(`/api/server/files/upload?path=${encodeURIComponent(path)}`, {
        method: 'POST',
        credentials: 'include',
        body: formData
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to upload file content');
    }

    return data;
}

export async function deleteFile(path) {
    const response = await fetch(`/api/server/files?path=${encodeURIComponent(path)}`, {
        method: 'DELETE',
        credentials: 'include'
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || 'Failed to delete file content');
    }

    return data;
}
