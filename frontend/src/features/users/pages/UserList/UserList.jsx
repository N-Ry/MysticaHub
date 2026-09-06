import { useEffect, useState } from "react";
import { getUsers } from "../../../../api/usersApi.js";
import PagingTable from "../../../../components/common/Table/PagingTable/PagingTable.jsx";
import styles from "./UserList.module.css"
import Avatar from "../../../../components/common/User/Avatar/Avatar.jsx";
import StatusBadge from "../../../../components/common/User/StatusBadge/StatusBadge.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";

export default function UserList() {
    const [users, setUsers] = useState([]);
    const [page, setPage] = useState(0);
    const [totalPages, setTotalPages] = useState(0);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);
    const pageSize = 10;

    useEffect(() => {
        async function loadUsers() {
            setLoading(true);
            setError(null);
            try {
                const data = await getUsers(page, pageSize);

                setUsers(data.content);
                setTotalPages(data.totalPages);

            } catch (error) {
                console.error(error);
                setError(
                    "ユーザー一覧を取得できませんでした。"
                );
            } finally {
                setLoading(false);
            }
        }

        loadUsers();
    }, [page]);

    const getUserStatus = (user) => {
        if (user.locked) {
            return "locked"
        } else if (user.enabled) {
            return "enabled"
        } else {
            return "disabled"
        }
    }

    return (
        <div className={styles.page}>

            {/* Title */}
            <div className="page-title">
                <div>
                    <h1>Users</h1>
                    <p>
                        Manage registered users.
                    </p>
                </div>
            </div>

            {/* User table */}
            <PagingTable
                totalPages={totalPages}
                isLoading={loading}
                isError={error}
                page={page}
                setPage={setPage}
            >
                <table>
                    <thead>
                        <tr>
                            <th>User</th>
                            <th>Email</th>
                            <th>Status</th>
                            <th>Created</th>
                            <th>Last Login</th>
                        </tr>
                    </thead>

                    <tbody>
                    {users.map(user => (
                        <tr key={user.id}>
                            <td>
                                <UserInfo user={user} />
                            </td>

                            <td>
                                {user.email}
                            </td>

                            <td>
                                <StatusBadge status={getUserStatus(user)} />
                            </td>

                            <td>
                                {formatDate(user.createdAt)}
                            </td>

                            <td>
                                {user.lastLoginAt ? formatDate(user.lastLoginAt) :"Never"}
                            </td>
                        </tr>
                    ))}
                    </tbody>
                </table>
            </PagingTable>
        </div>
    );
}


// 日付を表示用に変換
function formatDate(date) {
    if (!date) {
        return "-";
    }

    return new Date(date).toLocaleDateString(
        "ja-JP",
        {
            year: "numeric",
            month: "short",
            day: "numeric"
        }
    );
}

