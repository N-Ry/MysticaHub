import {useEffect, useRef, useState} from "react";
import {createBackup, deleteBackup, fetchBackups, getBackupFileUrl, restoreBackup} from "../../../../api/backupApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button, LinkButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {getWorldErrorMessage, getWorldResultMessage} from "../../../../utils/worldErrors.js";
import styles from "./BackupPanel.module.css";

const TYPE_VIEW = {
    MANUAL: {labelKey: "backup.types.manual", variant: "success"},
    AUTO: {labelKey: "backup.types.auto", variant: "neutral"},
    BEFORE_RESTORE: {labelKey: "backup.types.beforeRestore", variant: "warning"},
    BEFORE_OVERRIDE: {labelKey: "backup.types.beforeOverride", variant: "danger"},
    BEFORE_VERSION_CHANGE: {labelKey: "backup.types.beforeVersionChange", variant: "danger"},
};

const OPERATION_VIEW = {
    BACKUP: {progressKey: "backup.creating", doneKey: "backup.created"},
    RESTORE: {progressKey: "backup.restoring", doneKey: "backup.restored"},
};

/**
 * ワールドのバックアップ一覧と、作成・ダウンロード・復元・削除。
 * 処理はサーバー側で進むため、operation の変化に合わせて一覧と結果を取り直す。
 */
export default function BackupPanel({status, operation, onOperationChange}) {
    const {t, tRich, locale} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [overview, setOverview] = useState(null);
    const [target, setTarget] = useState(null); // {action: "restore" | "delete", backup}
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [reloadKey, setReloadKey] = useState(0);
    const lastFinishedAt = useRef(undefined);

    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchBackups();
                if (ignore) return;
                setOverview(data);

                // 画面を開く前に終わっていた処理の結果は知らせない
                const result = data.lastResult;
                const isNew = lastFinishedAt.current !== undefined && lastFinishedAt.current !== result?.finishedAt;
                lastFinishedAt.current = result?.finishedAt ?? null;
                if (!isNew || !OPERATION_VIEW[result?.operation]) return;

                if (result.error) {
                    showError(getWorldResultMessage(result.error));
                } else {
                    showSuccess(t(OPERATION_VIEW[result.operation].doneKey));
                }
            } catch (error) {
                if (!ignore) showError(getWorldErrorMessage(error));
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [operation, reloadKey, showError, showSuccess, t]);

    const run = async (action) => {
        setIsSubmitting(true);
        try {
            await action();
            setTarget(null);
        } catch (error) {
            showError(getWorldErrorMessage(error));
        } finally {
            setIsSubmitting(false);
        }
    };

    const handleCreate = () => run(async () => {
        await createBackup();
        onOperationChange("BACKUP");
    });

    const handleConfirm = () => run(async () => {
        if (target.action === "restore") {
            await restoreBackup(target.backup.name);
            onOperationChange("RESTORE");
        } else {
            await deleteBackup(target.backup.name);
            setReloadKey((key) => key + 1);
            showSuccess(t("backup.deleted"));
        }
    });

    const formatDate = (value) => new Date(value).toLocaleString(locale, {dateStyle: "medium", timeStyle: "short"});

    const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);
    const backups = overview?.backups ?? [];
    const isRestore = target?.action === "restore";
    // 今の本体より新しいバージョンで保存されたワールドは、戻しても開けない
    const isNewer = (backup) => backup.dataVersion != null && overview?.serverDataVersion != null
        && backup.dataVersion > overview.serverDataVersion;

    return (
        <Card
            title={t("backup.title")}
            description={t("backup.description")}
            padded={false}
            actions={overview?.canCreate && (
                <Button onClick={handleCreate} disabled={isBusy}>
                    <i className="bi bi-archive"></i>
                    {t("backup.create")}
                </Button>
            )}
        >
            {OPERATION_VIEW[operation] && (
                <p className={styles.progress} role="status">
                    <i className="bi bi-hourglass-split"></i>
                    {t(OPERATION_VIEW[operation].progressKey)}
                </p>
            )}

            {backups.length === 0 ? (
                <p className={styles.empty}>{overview ? t("backup.empty") : t("common.loading")}</p>
            ) : (
                <div className={styles.tallScroll}>
                    <table className={styles.table}>
                        <thead>
                        <tr>
                            <th>{t("backup.createdAt")}</th>
                            <th>{t("backup.type")}</th>
                            <th>{t("backup.minecraftVersion")}</th>
                            <th>{t("backup.size")}</th>
                            <th></th>
                        </tr>
                        </thead>
                        <tbody>
                        {backups.map((backup) => {
                            const view = TYPE_VIEW[backup.type];

                            return (
                                <tr key={backup.name}>
                                    <td>{formatDate(backup.createdAt)}</td>
                                    <td><Badge variant={view.variant}>{t(view.labelKey)}</Badge></td>
                                    <td>
                                        <span className={styles.version}>{backup.minecraftVersion ?? "-"}</span>
                                        {isNewer(backup) && <Badge variant="danger">{t("backup.newerThanServer")}</Badge>}
                                    </td>
                                    <td>{formatBytes(backup.size, 1)}</td>
                                    <td>
                                        <div className={styles.actions}>
                                            {overview.canDownload && (
                                                <LinkButton
                                                    variant="secondary"
                                                    size="sm"
                                                    href={getBackupFileUrl(backup.name)}
                                                    download
                                                >
                                                    <i className="bi bi-download"></i>
                                                    {t("common.download")}
                                                </LinkButton>
                                            )}
                                            {overview.canManage && (
                                                <>
                                                    <Button
                                                        variant="secondary"
                                                        size="sm"
                                                        disabled={isBusy}
                                                        onClick={() => setTarget({action: "restore", backup})}
                                                    >
                                                        {t("backup.restore")}
                                                    </Button>
                                                    <Button
                                                        variant="ghost"
                                                        size="sm"
                                                        disabled={isBusy}
                                                        onClick={() => setTarget({action: "delete", backup})}
                                                        aria-label={t("common.delete")}
                                                    >
                                                        <i className="bi bi-trash"></i>
                                                    </Button>
                                                </>
                                            )}
                                        </div>
                                    </td>
                                </tr>
                            );
                        })}
                        </tbody>
                    </table>
                </div>
            )}

            <ExclamationModal
                title={isRestore ? t("backup.restoreTitle") : t("backup.deleteTitle")}
                isOpen={target !== null}
                confirmDisabled={isBusy}
                confirmButtonText={isRestore ? t("backup.restore") : t("common.delete")}
                onConfirm={handleConfirm}
                onCancel={() => setTarget(null)}
                size="sm"
            >
                <p>
                    {target && tRich(isRestore ? "backup.restoreConfirm" : "backup.deleteConfirm", {
                        date: <strong key="date">{formatDate(target.backup.createdAt)}</strong>,
                    })}
                </p>
                {isRestore ? (
                    <ul className={styles.notes}>
                        {target && isNewer(target.backup) && (
                            <li className={styles.danger}>{t("backup.restoreNewerNote", {version: target.backup.minecraftVersion})}</li>
                        )}
                        {status === "ONLINE" && <li>{t("backup.restoreStopNote")}</li>}
                        <li>{t("backup.restoreLossNote")}</li>
                        <li>{t("backup.restoreSafetyNote")}</li>
                    </ul>
                ) : (
                    <p>{t("common.irreversible")}</p>
                )}
            </ExclamationModal>
        </Card>
    );
}
