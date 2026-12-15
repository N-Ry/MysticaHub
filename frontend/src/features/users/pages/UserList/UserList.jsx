import { useEffect, useState } from "react";
import { changeUserStatus, getUsers } from "../../../../api/usersApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import PagingTable from "../../../../components/common/Table/PagingTable/PagingTable.jsx";
import styles from "./UserList.module.css"
import StatusBadge from "../../../../components/common/User/StatusBadge/StatusBadge.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";

const PAGE_SIZE = 10;

// 状態ごとにできる操作
const STATUS_ACTION = {
    pending: {name: "enable", labelKey: "users.enable", doneKey: "users.enabledDone", variant: "primary"},
    enabled: {name: "lock", labelKey: "users.lock", doneKey: "users.lockedDone", variant: "secondary"},
    locked: {name: "unlock", labelKey: "users.unlock", doneKey: "users.unlockedDone", variant: "secondary"},
};

export default function UserList() {
    const {t, tRich, locale} = useI18n();
    const {user: currentUser} = useAuth();
    const [users, setUsers] = useState([]);
    const [page, setPage] = useState(1); // 1 始まり（API は 0 始まり）
    const [totalPages, setTotalPages] = useState(0);
    const [loading, setLoading] = useState(true);
    const [lockTarget, setLockTarget] = useState(null); // ロックの確認中のユーザー
    const [isSubmitting, setIsSubmitting] = useState(false);
    const {showError} = useError();
    const {showSuccess} = useSuccess();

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
            return "pending"
        }
    }

    const changeStatus = async (user, action) => {
        setIsSubmitting(true);
        try {
            const updated = await changeUserStatus(user.id, action.name);
            setUsers((current) => current.map((item) => item.id === updated.id ? updated : item));
            setLockTarget(null);
            showSuccess(t(action.doneKey, {name: updated.displayName}));
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsSubmitting(false);
        }
    };

    const renderAction = (user) => {
        if (user.id === currentUser?.id) return null;

        const action = STATUS_ACTION[getUserStatus(user)];
        const handleClick = () => action.name === "lock" ? setLockTarget(user) : changeStatus(user, action);

        return (
            <Button variant={action.variant} size="sm" disabled={isSubmitting} onClick={handleClick}>
                {t(action.labelKey)}
            </Button>
        );
    };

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
                        <th className={styles.wide}>{t("users.user")}</th>
                        <th className={styles.wide}>{t("users.email")}</th>
                        <th>{t("users.status")}</th>
                        <th>{t("users.created")}</th>
                        <th>{t("users.lastLogin")}</th>
                        <th></th>
                    </tr>
                </thead>

                <tbody>
                {users.map(user => (
                    <tr key={user.id}>
                        <td>
                            <UserInfo user={user} />
                        </td>

                        <td className={styles.email} title={user.email}>
                            {user.email}
                        </td>

                        <td>
                            <StatusBadge status={getUserStatus(user)} />
                        </td>

                        <td>
                            {formatDate(user.createdAt, locale)}
                        </td>

                        <td>
                            {user.lastLoginAt ? formatDateTime(user.lastLoginAt, locale) : t("users.never")}
                        </td>

                        <td className={styles.actions}>
                            {renderAction(user)}
                        </td>
                    </tr>
                ))}
                </tbody>
            </PagingTable>

            <ExclamationModal
                title={t("users.lockTitle")}
                isOpen={lockTarget !== null}
                confirmDisabled={isSubmitting}
                confirmButtonText={t("users.lock")}
                onConfirm={() => changeStatus(lockTarget, STATUS_ACTION.enabled)}
                onCancel={() => setLockTarget(null)}
                size="sm"
            >
                <p>
                    {lockTarget && tRich("users.lockConfirm", {
                        name: <strong key="name">{lockTarget.displayName}</strong>,
                    })}
                </p>
                <p>{t("users.lockNote")}</p>
            </ExclamationModal>
        </div>
    );
}


// 日時を表示用に変換
function formatDateTime(date, locale) {
    return new Date(date).toLocaleString(
        locale,
        {
            year: "numeric",
            month: "short",
            day: "numeric",
            hour: "2-digit",
            minute: "2-digit"
        }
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

