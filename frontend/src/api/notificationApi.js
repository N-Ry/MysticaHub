async function request(path = "", method = "GET") {
    const response = await fetch(`/api/notifications${path}`, {method, credentials: "include"});

    if (!response.ok) {
        const error = new Error("Notification request failed");
        error.status = response.status;
        throw error;
    }

    return response.status === 204 ? null : response.json();
}

/** 新しい順 */
export const fetchNotifications = () => request();

export const fetchUnreadCount = async () => (await request("/unread-count")).count;

export const markNotificationRead = (id) => request(`/${id}/read`, "POST");

/** lastId より後に届いたものは未読のまま残る */
export const markAllNotificationsRead = (lastId) => request(`/read-all?lastId=${lastId}`, "POST");
