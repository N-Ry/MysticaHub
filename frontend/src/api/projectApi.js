async function request(path = "", options = {}) {
    const response = await fetch(`/api/projects${path}`, {credentials: "include", ...options});

    if (!response.ok) {
        // エラー表示側（getFriendlyErrorMessage）で判別できるように status を付与する
        const error = new Error("Project request failed");
        error.status = response.status;
        throw error;
    }

    return response.status === 204 ? null : response.json();
}

const withBody = (method, body) => ({
    method,
    headers: {"Content-Type": "application/json"},
    body: JSON.stringify(body),
});

/** 新しい順にすべて返る */
export const getProjects = () => request();

export const getProject = (id) => request(`/${id}`);

// values: {name, description, status, startDate, dueDate}。日付は YYYY-MM-DD か null
export const createProject = (values) => request("", withBody("POST", values));

/** version には編集を始めたときの値を渡す。ほかの人が先に変更していたら 409 になる */
export const updateProject = (id, values, version) => request(`/${id}`, withBody("PUT", {...values, version}));

export const deleteProject = (id) => request(`/${id}`, {method: "DELETE"});

export const getMemberCandidates = (id) => request(`/${id}/member-candidates`);

// 以下は、どれも更新後のプロジェクトを返す

/** 参加していなければ追加し、参加していれば役割を変える。role: MANAGER か MEMBER */
export const putMember = (id, userId, role) => request(`/${id}/members/${userId}`, withBody("PUT", {role}));

export const removeMember = (id, userId) => request(`/${id}/members/${userId}`, {method: "DELETE"});

export const changeOwner = (id, userId) => request(`/${id}/owner/${userId}`, {method: "PUT"});
