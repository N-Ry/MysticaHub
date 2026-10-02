
export async function getDashboard(){

    const response = await fetch(`/api/dashboard`, {
            method: "GET",
            credentials: "include",
    });

    const data = await response.json();

    if (!response.ok) {
        throw new Error(data.error || "Failed to fetch dashboard data.")
    }

    return data;
}
