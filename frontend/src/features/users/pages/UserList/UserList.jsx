import { useEffect, useState } from "react";
import { getUsers } from "../../../../api/usersApi.js";
import PagingTable from "../../../../components/common/Table/PagingTable/PagingTable.jsx";
import styles from "./UserList.module.css"
import StatusBadge from "../../../../components/common/User/StatusBadge/StatusBadge.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";

const PAGE_SIZE = 10;

export default function UserList() {
    const {t, locale} = useI18n();
    const [users, setUsers] = useState([]);
    const [page, setPage] = useState(1); // 1 始まり（API は 0 始まり）
    const [totalPages, setTotalPages] = useState(0);
    const [loading, setLoading] = useState(true);
    const {showError} = useError();

    useEffect(() => {
        // ページを続けて切り替えたとき、古い応答で上書きしないようにする
        let ignore = false;

        async function loadUsers() {
            setLoading(true);
            try {
                const data = await getUsers(page - 1, PAGE_SIZE);
                if (ignore) return;

                setUsers(data.content);
                setTotalPages(data.totalPages);
            } catch (error) {
                if (ignore) return;

                console.error(error);
                showError(t("users.loadFailed"));
            } finally {
                if (!ignore) setLoading(false);
            }
        }

        loadUsers();

        return () => {
            ignore = true;
        };
    }, [page, showError, t]);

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
                    <h1>{t("users.title")}</h1>
                    <p>
                        {t("users.subtitle")}
                    </p>
                </div>
            </div>

            {/* User table */}
            <PagingTable
                totalPages={totalPages}
                isLoading={loading}
                page={page}
                onPageChange={setPage}
            >
                <thead>
                    <tr>
                        <th>{t("users.user")}</th>
                        <th>{t("users.email")}</th>
                        <th>{t("users.status")}</th>
                        <th>{t("users.created")}</th>
                        <th>{t("users.lastLogin")}</th>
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
                            {formatDate(user.createdAt, locale)}
                        </td>

                        <td>
                            {user.lastLoginAt ? formatDate(user.lastLoginAt, locale) : t("users.never")}
                        </td>
                    </tr>
                ))}
                </tbody>
            </PagingTable>
        </div>
    );
}


// 日付を表示用に変換
function formatDate(date, locale) {
    if (!date) {
        return "-";
    }

    return new Date(date).toLocaleDateString(
        locale,
        {
            year: "numeric",
            month: "short",
            day: "numeric"
        }
    );
}

