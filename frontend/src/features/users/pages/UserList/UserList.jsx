import { useEffect, useState } from "react";
import { changeUserRole, changeUserStatus, getRoles, getUsers } from "../../../../api/usersApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import FilterBar, {FilterField} from "../../../../components/common/Form/FilterBar/FilterBar.jsx";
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

    const changeFilters = (changes) => {
        setFilters((current) => ({...current, ...changes}));
        setPage(1);
    };

    const isFiltered = Boolean(filters.status || filters.role);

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
            <FilterBar
                placeholder={t("users.search")}
                onSearch={(keyword) => changeFilters({keyword})}
                filters={{status: filters.status, role: filters.role}}
                onApply={changeFilters}
                renderFilters={(draft, change) => (
                    <>
                        <FilterField
                            label={t("users.status")}
                            allLabel={t("users.allStatuses")}
                            value={draft.status}
                            onChange={(status) => change({status})}
                            options={STATUS_FILTERS.map(({value, labelKey}) => ({value, label: t(labelKey)}))}
                        />
                        <FilterField
                            label={t("users.role")}
                            allLabel={t("users.allRoles")}
                            value={draft.role}
                            onChange={(role) => change({role})}
                            options={roles.map(({name, displayName}) => ({value: name, label: displayName ?? name}))}
                        />
                    </>
                )}
                isFiltered={isFiltered}
                onClear={() => changeFilters(NO_FILTERS)}
                count={t("users.count", {count: totalUsers})}
            />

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
                {users.length === 0 && !loading && (
                    <tr><td colSpan={7} className={styles.empty}>{t("search.noResults")}</td></tr>
                )}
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

