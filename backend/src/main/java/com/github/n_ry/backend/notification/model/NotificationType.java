package com.github.n_ry.backend.notification.model;

/** 画面側で文言に変換する。追加したら utils/notification.js と、i18n の notifications.types にも足す */
public enum NotificationType {
    // ===== 申請・提案した本人へ =====
    CHANGE_APPROVED(Target.CHANGE),
    CHANGE_RETURNED(Target.CHANGE),
    CHANGE_CHECK_FAILED(Target.CHANGE),
    CHANGE_MERGED(Target.CHANGE),
    CHANGE_REVERTED(Target.CHANGE),
    /** 本人以外が取り下げた */
    CHANGE_CANCELLED(Target.CHANGE),
    /** ワールド全体の上書きに伴って取り下げられた */
    CHANGE_WITHDRAWN(Target.CHANGE),
    /** 承認された後に、承認待ちへ戻った */
    CHANGE_REOPENED(Target.CHANGE),

    OVERRIDE_APPROVED(Target.OVERRIDE),
    OVERRIDE_REJECTED(Target.OVERRIDE),
    OVERRIDE_CHECK_FAILED(Target.OVERRIDE),
    OVERRIDE_APPLIED(Target.OVERRIDE),
    OVERRIDE_CANCELLED(Target.OVERRIDE),
    OVERRIDE_REOPENED(Target.OVERRIDE),

    /** 件名には、変更後のロールの名前が入る */
    ROLE_CHANGED(Target.USER),

    // ===== プロジェクトの参加者へ。役割はプロジェクトごとに違うため、宛先は送る側で決める =====
    PROJECT_JOINED(Target.PROJECT),
    TASK_ASSIGNED(Target.TASK),
    TASK_SUBMITTED(Target.TASK, true),
    TASK_APPROVED(Target.TASK),
    TASK_RETURNED(Target.TASK),
    TASK_DUE_SOON(Target.TASK, true),

    // ===== 対応する人へ。役割は SecurityConfig で、その操作を許しているものに揃える =====
    CHANGE_SUBMITTED(Target.CHANGE, "MODERATOR"),
    CHANGE_READY(Target.CHANGE, "ADMIN"),
    OVERRIDE_SUBMITTED(Target.OVERRIDE, "ADMIN"),
    OVERRIDE_READY(Target.OVERRIDE, "ADMIN"),
    USER_REGISTERED(Target.USER, "ADMIN"),

    // ===== 運用の異常。起動できる役割と、ワールドの処理を実行できる役割に知らせる =====
    SERVER_CRASHED(Target.SERVER, "MODERATOR"),
    /** ワールドの処理のために止めた後、起動し直せなかった */
    SERVER_RESTART_FAILED(Target.SERVER, "MODERATOR"),
    /** 自動バックアップのみ */
    BACKUP_FAILED(Target.SERVER, "ADMIN"),
    RESTORE_FAILED(Target.SERVER, "ADMIN"),
    MERGE_FAILED(Target.SERVER, "ADMIN"),
    REVERT_FAILED(Target.SERVER, "ADMIN"),
    OVERRIDE_FAILED(Target.SERVER, "ADMIN");

    public enum Target { CHANGE, OVERRIDE, USER, SERVER, PROJECT, TASK }

    private final Target target;
    private final String role;
    private final boolean requestsAction;

    NotificationType(Target target) {
        this(target, false);
    }

    NotificationType(Target target, boolean requestsAction) {
        this(target, null, requestsAction);
    }

    NotificationType(Target target, String role) {
        this(target, role, true);
    }

    NotificationType(Target target, String role, boolean requestsAction) {
        this.target = target;
        this.role = role;
        this.requestsAction = requestsAction;
    }

    public Target target() {
        return target;
    }

    /** この役割以上の全員に届く。本人だけに届くものは null */
    public String role() {
        return role;
    }

    /** 対応を求めるもの。誰かが対応すると既読になる */
    public boolean requestsAction() {
        return requestsAction;
    }
}
