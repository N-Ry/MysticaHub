import { useEffect, useState } from "react";
import {Link, useSearchParams} from "react-router-dom";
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

// 承認待ちと却下済みはそれぞれのタブに分けるため、通常の一覧で絞り込める状態はこの 2 つだけ
const STATUS_FILTERS = [
    {value: "enabled", labelKey: "users.active"},
    {value: "locked", labelKey: "users.locked"},
];

const ACTIONS = {
    enable: {name: "enable", labelKey: "users.enable", doneKey: "users.enabledDone", variant: "primary"},
    reject: {name: "reject", labelKey: "users.reject", doneKey: "users.rejectedDone", variant: "secondary"},
    restore: {name: "restore", labelKey: "users.restore", doneKey: "users.restoredDone", variant: "secondary"},
    lock: {name: "lock", labelKey: "users.lock", doneKey: "users.lockedDone", variant: "secondary"},
    unlock: {name: "unlock", labelKey: "users.unlock", doneKey: "users.unlockedDone", variant: "secondary"},
};

// 状態ごとにできる操作
const STATUS_ACTIONS = {
    pending: [ACTIONS.reject, ACTIONS.enable],
    enabled: [ACTIONS.lock],
    locked: [ACTIONS.unlock],
    rejected: [ACTIONS.restore],
};

// 実行する前に確認する操作
const CONFIRMATIONS = {
    lock: {titleKey: "users.lockTitle", promptKey: "users.lockConfirm", noteKey: "users.lockNote"},
    reject: {titleKey: "users.rejectTitle", promptKey: "users.rejectConfirm", noteKey: "users.rejectNote"},
};

// status は一覧の取得に使う状態。users では絞り込みが無ければ approved（有効かロック中）にする
const VIEWS = [
    {id: "users", to: "/users", icon: "bi-people", labelKey: "users.views.users", status: "approved"},
    {id: "pending", to: "/users?view=pending", icon: "bi-person-check", labelKey: "users.pending", status: "pending", emptyKey: "users.noPending"},
    {id: "rejected", to: "/users?view=rejected", icon: "bi-person-x", labelKey: "users.rejected", status: "rejected", emptyKey: "users.noRejected"},
];

// ユーザーを表示するタブ
const getView = (status) => status === "pending" || status === "rejected" ? status : "users";

export default function UserList() {
    const [searchParams] = useSearchParams();
    const requested = searchParams.get("view");
    const view = VIEWS.some(({id}) => id === requested) ? requested : VIEWS[0].id;

    // key でタブの切り替え時に検索条件とページをリセットする
    return <UserListContent key={view} view={view}/>;
}

function UserListContent({view}) {
    const currentView = VIEWS.find(({id}) => id === view);
    const isUsersView = view === "users";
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
    const [confirming, setConfirming] = useState(null); // 確認中の操作（{user, action}）
    const [reloadCount, setReloadCount] = useState(0);
    const [pendingCount, setPendingCount] = useState(0);
    const [statusChanges, setStatusChanges] = useState(0); // 承認待ちの人数を取り直すきっかけ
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
        let ignore = false;

        getUsers(0, 1, {status: "pending"})
            .then((data) => {
                if (!ignore) setPendingCount(data.totalElements);
            })
            .catch((error) => console.error(error)); // 人数は補助的な表示なので、失敗しても知らせない

        return () => {
            ignore = true;
        };
    }, [statusChanges]);

    useEffect(() => {
        // ページを続けて切り替えたとき、古い応答で上書きしないようにする
        let ignore = false;

        async function loadUsers() {
            setLoading(true);
            try {
                const data = await getUsers(page - 1, PAGE_SIZE, {
                    ...filters,
                    status: isUsersView && filters.status ? filters.status : currentView.status,
                });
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
    }, [page, filters, isUsersView, currentView, reloadCount, showError, t]);

    const getUserStatus = (user) => {
        if (user.rejected) {
            return "rejected"
        } else if (user.locked) {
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
            setStatusChanges((count) => count + 1);
            if (getView(getUserStatus(updated)) === view) {
                replaceUser(updated);
            } else if (users.length === 1 && page > 1) {
                setPage(page - 1); // 最後の 1 人がいなくなったページには留まらない
            } else {
                setReloadCount((count) => count + 1);
            }
            setConfirming(null);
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

    const renderActions = (user) => (
        <div className={styles.buttons}>
            {STATUS_ACTIONS[getUserStatus(user)].map((action) => (
                <Button
                    key={action.name}
                    variant={action.variant}
                    size="sm"
                    disabled={isSubmitting}
                    onClick={() => CONFIRMATIONS[action.name] ? setConfirming({user, action}) : changeStatus(user, action)}
                >
                    {t(action.labelKey)}
                </Button>
            ))}
        </div>
    );

    const confirmation = confirming && CONFIRMATIONS[confirming.action.name];

    return (
        <Page title={t("users.title")} subtitle={t("users.subtitle")} className={styles.page}>
            <nav className={styles.tabs} aria-label={t("users.views.label")}>
                {VIEWS.map(({id, to, icon, labelKey}) => (
                    <Link key={id} to={to} replace className={styles.tab} aria-current={view === id ? "page" : undefined}>
                        <i className={`bi ${icon}`}></i> {t(labelKey)}
                        {id === "pending" && pendingCount > 0 && <span className={styles.count}>{pendingCount}</span>}
                    </Link>
                ))}
            </nav>

            <FilterBar
                placeholder={t("users.search")}
                onSearch={(keyword) => changeFilters({keyword})}
                filters={{status: filters.status, role: filters.role}}
                onApply={changeFilters}
                renderFilters={(draft, change) => (
                    <>
                        {isUsersView && (
                            <FilterField
                                label={t("users.status")}
                                allLabel={t("users.allStatuses")}
                                value={draft.status}
                                onChange={(status) => change({status})}
                                options={STATUS_FILTERS.map(({value, labelKey}) => ({value, label: t(labelKey)}))}
                            />
                        )}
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
                        <th className={styles.actions}></th>
                    </tr>
                </thead>

                <tbody>
                {users.length === 0 && !loading && (
                    <tr><td colSpan={7} className={styles.empty}>
                        {t(currentView.emptyKey && !filters.keyword && !isFiltered ? currentView.emptyKey : "search.noResults")}
                    </td></tr>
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
                                : renderActions(user)}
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
                title={confirmation && t(confirmation.titleKey)}
                isOpen={confirming !== null}
                confirmDisabled={isSubmitting}
                confirmButtonText={confirming && t(confirming.action.labelKey)}
                onConfirm={() => changeStatus(confirming.user, confirming.action)}
                onCancel={() => setConfirming(null)}
                size="sm"
            >
                <p>
                    {confirming && tRich(confirmation.promptKey, {
                        name: <strong key="name">{confirming.user.displayName}</strong>,
                    })}
                </p>
                <p>{confirmation && t(confirmation.noteKey)}</p>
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

