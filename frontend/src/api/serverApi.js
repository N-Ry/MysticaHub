export async function runServer() {
    try {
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

    } catch (error) {
        console.error("Failed to start server", error);
    }
}

export async function stopServer() {
    try {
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
    } catch (error) {
        console.error("Failed to stop server", error);
    }
}

export async function sendCommand(command) {
    try {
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

    } catch (error) {
        console.error('Error sending command:', error);
    }
}

export async function fetchServerStatus() {
    try {
        const response = await fetch(`/api/server/status`, {
            method: 'GET',
            credentials: "include",
            headers: {
                'Content-Type': 'application/json',
            },
        });

        if (!response.ok) {
            throw new Error('Failed to fetch server status');
        }

        return await response.json();
    } catch (error) {
        console.error('Error fetching server status:', error);
    }
}

export async function fetchServerMetrics() {
    try {
        const response = await fetch(`/api/server/metrics`, {
            method: 'GET',
            credentials: "include",
            headers: {
                'Content-Type': 'application/json',
            },
        });

        if (!response.ok) {
            throw new Error('Failed to fetch metrics');
        }

        return await response.json();
    } catch (error) {
        console.error('Error fetching metrics:', error);
    }
}
