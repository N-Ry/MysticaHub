import {getTaskPath} from "./roadmap.js";
import {getWorldResultMessage} from "./worldErrors.js";

const toChange = (id) => `/server?tab=world&change=${id}`;
const toOverride = (id) => `/server?tab=world&override=${id}`;
const toPendingUsers = () => "/users?view=pending";
const toServer = () => "/server";
const toWorld = () => "/server?tab=world";
const toBackups = () => "/server?tab=backups";
// ロールはプロフィールで確かめられる
const toProfile = (id, user) => `/users/${user.username}`;

const toProject = (id) => `/projects/${id}`;
const toTask = (id, user, projectId) => getTaskPath(projectId, id);

const TYPE_VIEW = {
    CHANGE_APPROVED: {icon: "bi-check-circle", variant: "success", to: toChange},
    CHANGE_RETURNED: {icon: "bi-arrow-return-left", variant: "danger", to: toChange},
    CHANGE_CHECK_FAILED: {icon: "bi-x-circle", variant: "danger", to: toChange},
    CHANGE_MERGED: {icon: "bi-box-arrow-in-down", variant: "success", to: toChange},
    CHANGE_REVERTED: {icon: "bi-arrow-counterclockwise", variant: "warning", to: toChange},
    CHANGE_CANCELLED: {icon: "bi-trash", variant: "danger", to: toChange},
    CHANGE_WITHDRAWN: {icon: "bi-trash", variant: "danger", to: toChange},
    CHANGE_REOPENED: {icon: "bi-hourglass-split", variant: "warning", to: toChange},
    OVERRIDE_APPROVED: {icon: "bi-check-circle", variant: "success", to: toOverride},
    OVERRIDE_REJECTED: {icon: "bi-x-circle", variant: "danger", to: toOverride},
    OVERRIDE_CHECK_FAILED: {icon: "bi-x-circle", variant: "danger", to: toOverride},
    OVERRIDE_APPLIED: {icon: "bi-globe-asia-australia", variant: "success", to: toOverride},
    OVERRIDE_CANCELLED: {icon: "bi-trash", variant: "danger", to: toOverride},
    OVERRIDE_REOPENED: {icon: "bi-hourglass-split", variant: "warning", to: toOverride},
    CHANGE_SUBMITTED: {icon: "bi-clipboard-check", variant: "warning", to: toChange},
    CHANGE_READY: {icon: "bi-box-arrow-in-down", variant: "warning", to: toChange},
    OVERRIDE_SUBMITTED: {icon: "bi-clipboard-check", variant: "warning", to: toOverride},
    OVERRIDE_READY: {icon: "bi-globe-asia-australia", variant: "warning", to: toOverride},
    PROJECT_JOINED: {icon: "bi-person-plus", variant: "success", to: toProject},
    TASK_ASSIGNED: {icon: "bi-person-check", variant: "warning", to: toTask},
    TASK_SUBMITTED: {icon: "bi-clipboard-check", variant: "warning", to: toTask},
    TASK_APPROVED: {icon: "bi-check-circle", variant: "success", to: toTask},
    TASK_RETURNED: {icon: "bi-arrow-return-left", variant: "danger", to: toTask},
    TASK_DUE_SOON: {icon: "bi-calendar-event", variant: "warning", to: toTask},
    USER_REGISTERED: {icon: "bi-person-check", variant: "warning", to: toPendingUsers},
    SERVER_CRASHED: {icon: "bi-exclamation-triangle", variant: "danger", to: toServer},
    SERVER_RESTART_FAILED: {icon: "bi-exclamation-triangle", variant: "danger", to: toServer},
    BACKUP_FAILED: {icon: "bi-archive", variant: "danger", to: toBackups},
    RESTORE_FAILED: {icon: "bi-archive", variant: "danger", to: toBackups},
    MERGE_FAILED: {icon: "bi-x-circle", variant: "danger", to: toWorld},
    REVERT_FAILED: {icon: "bi-x-circle", variant: "danger", to: toWorld},
    OVERRIDE_FAILED: {icon: "bi-x-circle", variant: "danger", to: toWorld},
    ROLE_CHANGED: {icon: "bi-person-gear", variant: "warning", to: toProfile},
};

const ERROR_TYPES = [
    "CHANGE_CHECK_FAILED",
    "OVERRIDE_CHECK_FAILED",
    "BACKUP_FAILED",
    "RESTORE_FAILED",
    "MERGE_FAILED",
    "REVERT_FAILED",
    "OVERRIDE_FAILED",
];

/** 画面より新しいバックエンドから届いた、知らない種類は null */
export function getNotificationView({type, targetId, projectId, detail}, user) {
    const view = TYPE_VIEW[type];
    if (!view) return null;

    return {
        ...view,
        to: view.to(targetId, user, projectId),
        // 処理の失敗にはエラーコード、それ以外には承認者のコメントが入る
        detail: ERROR_TYPES.includes(type) ? getWorldResultMessage(detail) : detail,
    };
}
