import { useEffect, useState } from "react";
import { changeUserRole, changeUserStatus, getRoles, getUsers } from "../../../../api/usersApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import PagingTable from "../../../../components/common/Table/PagingTable/PagingTable.jsx";
import Page from "../../../../components/layouts/Page/Page.jsx";
import styles from "./UserList.module.css"
import StatusBadge from "../../../../components/common/User/StatusBadge/StatusBadge.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import RoleModal from "../../components/RoleModal/RoleModal.jsx";

const PAGE_SIZE = 10;
const SEARCH_DELAY_MS = 300; // 入力が止まってから検索するまでの時間
const NO_FILTERS = {keyword: "", status: "", role: ""};

const STATUS_FILTERS = [
    {value: "pending", labelKey: "users.pending"},
    {value: "enabled", labelKey: "users.active"},
    {value: "locked", labelKey: "users.locked"},
];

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
    const [totalUsers, setTotalUsers] = useState(0);
    const [filters, setFilters] = useState(NO_FILTERS);
    const [keywordInput, setKeywordInput] = useState("");
    const [roles, setRoles] = useState([]);
    const [roleTarget, setRoleTarget] = useState(null); // ロールを変更中のユーザー
    const [loading, setLoading] = useState(true);
    const [lockTarget, setLockTarget] = useState(null); // ロックの確認中のユーザー
    const [isSubmitting, setIsSubmitting] = useState(false);
    const {showError} = useError();
    const {showSuccess} = useSuccess();

    useEffect(() => {
        getRoles().then(setRoles).catch((error) => {
            console.error(error);
            showError(t("users.rolesLoadFailed"));
        });
    }, [showError, t]);

    useEffect(() => {
        const timer = setTimeout(() => {
            if (keywordInput.trim() === filters.keyword) return;

            setFilters((current) => ({...current, keyword: keywordInput.trim()}));
            setPage(1);
        }, SEARCH_DELAY_MS);

        return () => clearTimeout(timer);
    }, [keywordInput, filters.keyword]);

    useEffect(() => {
        // ページを続けて切り替えたとき、古い応答で上書きしないようにする
        let ignore = false;

        async function loadUsers() {
            setLoading(true);
            try {
                const data = await getUsers(page - 1, PAGE_SIZE, filters);
                if (ignore) return;

                setUsers(data.content);
                setTotalPages(data.totalPages);
                setTotalUsers(data.totalElements);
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
    }, [page, filters, showError, t]);

    const getUserStatus = (user) => {
        if (user.locked) {
            return "locked"
        } else if (user.enabled) {
            return "enabled"
        } else {
            return "pending"
        }
    }

    const changeFilter = (name, value) => {
        setFilters((current) => ({...current, [name]: value}));
        setPage(1);
    };

    const clearFilters = () => {
        setKeywordInput("");
        setFilters(NO_FILTERS);
        setPage(1);
    };

    const replaceUser = (updated) =>
        setUsers((current) => current.map((item) => item.id === updated.id ? updated : item));

    const changeRole = async (user, role) => {
        setIsSubmitting(true);
        try {
            const updated = await changeUserRole(user.id, role);
            replaceUser(updated);
            setRoleTarget(null);
            showSuccess(t("users.roleChangedDone", {name: updated.displayName, role: updated.role ?? updated.roleName}));
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsSubmitting(false);
        }
    };

    const changeStatus = async (user, action) => {
        setIsSubmitting(true);
        try {
            const updated = await changeUserStatus(user.id, action.name);
            replaceUser(updated);
            setLockTarget(null);
            showSuccess(t(action.doneKey, {name: updated.displayName}));
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsSubmitting(false);
        }
    };

    // 管理者が一人もいなくならないよう、自分のロールは変更できない
    const renderRole = (user) => {
        const badge = (
            <Badge variant={user.admin ? "success" : "neutral"}>
                {user.role ?? user.roleName}
            </Badge>
        );
        if (!currentUser?.admin || user.id === currentUser.id) return badge;

        const label = t("users.changeRole", {name: user.displayName});
        return (
            <button
                type="button"
                className={styles.roleButton}
                title={label}
                aria-label={`${user.role ?? user.roleName} - ${label}`}
                disabled={isSubmitting || roles.length === 0}
                onClick={() => setRoleTarget(user)}
            >
                {badge}
                <i className="bi bi-pencil"></i>
            </button>
        );
    };

    const renderAction = (user) => {
        const action = STATUS_ACTION[getUserStatus(user)];
        const handleClick = () => action.name === "lock" ? setLockTarget(user) : changeStatus(user, action);

        return (
            <Button variant={action.variant} size="sm" disabled={isSubmitting} onClick={handleClick}>
                {t(action.labelKey)}
            </Button>
        );
    };

    return (
        <Page title={t("users.title")} subtitle={t("users.subtitle")} className={styles.page}>
            {/* Search and filters */}
            <div className={styles.filters}>
                <input
                    type="search"
                    className={styles.search}
                    placeholder={t("users.search")}
                    aria-label={t("users.search")}
                    value={keywordInput}
                    onChange={(event) => setKeywordInput(event.target.value)}
                />
                <select
                    aria-label={t("users.status")}
                    value={filters.status}
                    onChange={(event) => changeFilter("status", event.target.value)}
                >
                    <option value="">{t("users.allStatuses")}</option>
                    {STATUS_FILTERS.map(({value, labelKey}) => (
                        <option key={value} value={value}>{t(labelKey)}</option>
                    ))}
                </select>
                <select
                    aria-label={t("users.role")}
                    value={filters.role}
                    onChange={(event) => changeFilter("role", event.target.value)}
                >
                    <option value="">{t("users.allRoles")}</option>
                    {roles.map((role) => (
                        <option key={role.name} value={role.name}>{role.displayName ?? role.name}</option>
                    ))}
                </select>
                {(keywordInput || filters.status || filters.role) && (
                    <Button variant="ghost" size="sm" onClick={clearFilters}>{t("users.clearFilters")}</Button>
                )}
                <span className={styles.count} role="status">{t("users.count", {count: totalUsers})}</span>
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
                        <th>{t("users.role")}</th>
                        <th>{t("users.status")}</th>
                        <th>{t("users.created")}</th>
                        <th className={styles.lastLogin}>{t("users.lastLogin")}</th>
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
                            {renderRole(user)}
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
                            {user.id === currentUser?.id
                                ? <Badge variant="neutral">{t("users.you")}</Badge>
                                : renderAction(user)}
                        </td>
                    </tr>
                ))}
                </tbody>
            </PagingTable>

            {roleTarget && (
                <RoleModal
                    key={roleTarget.id}
                    user={roleTarget}
                    roles={roles}
                    isSubmitting={isSubmitting}
                    onSubmit={changeRole}
                    onClose={() => setRoleTarget(null)}
                />
            )}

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
        </Page>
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

