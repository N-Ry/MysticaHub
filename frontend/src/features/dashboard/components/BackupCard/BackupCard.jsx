import {useEffect, useState} from "react";
import {Link} from "react-router-dom";
import {createBackup, fetchBackups} from "../../../../api/backupApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {getWorldErrorMessage, getWorldResultMessage} from "../../../../utils/worldErrors.js";
import styles from "./BackupCard.module.css";

const OLD_AFTER_MS = 2 * 24 * 60 * 60 * 1000;

const TYPE_LABEL_KEY = {
    MANUAL: "backup.types.manual",
    AUTO: "backup.types.auto",
    BEFORE_RESTORE: "backup.types.beforeRestore",
    BEFORE_OVERRIDE: "backup.types.beforeOverride",
    BEFORE_VERSION_CHANGE: "backup.types.beforeVersionChange",
};

export default function BackupCard({server, onServerChange}) {
    const {t, locale} = useI18n();
    const {showError} = useError();
    const [overview, setOverview] = useState(null);
    const [isOld, setIsOld] = useState(false);
    const [failed, setFailed] = useState(false);
    const [isSubmitting, setIsSubmitting] = useState(false);

    const {status, operation} = server;

    // 処理はサーバー側で進むため、operation の変化に合わせて取り直す
    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchBackups();
                if (ignore) return;

                const latest = data.backups[0];
                setOverview(data);
                setIsOld(Boolean(latest) && Date.now() - new Date(latest.createdAt).getTime() > OLD_AFTER_MS);
                setFailed(false);
            } catch {
                if (!ignore) setFailed(true);
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [operation]);

    const handleCreate = async () => {
        setIsSubmitting(true);
        try {
            await createBackup();
            onServerChange({operation: "BACKUP"});
        } catch (error) {
            showError(getWorldErrorMessage(error));
        } finally {
            setIsSubmitting(false);
        }
    };

    const renderBody = () => {
        if (failed) return <p className={styles.note}>{t("dashboard.backupUnavailable")}</p>;
        if (!overview) return <p className={styles.note}>{t("common.loading")}</p>;

        const latest = overview.backups[0];
        const lastError = overview.lastResult?.operation === "BACKUP" ? overview.lastResult.error : null;
        const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);

        return (
            <div className={styles.content}>
                {latest ? (
                    <div>
                        <div className={styles.date}>
                            {new Date(latest.createdAt).toLocaleString(locale, {dateStyle: "medium", timeStyle: "short"})}
                        </div>
                        <div className={styles.note}>
                            {t(TYPE_LABEL_KEY[latest.type])} · {formatBytes(latest.size, 1)}
                        </div>
                    </div>
                ) : (
                    <p className={styles.warning}>{t("backup.empty")}</p>
                )}

                {/* 停止中は、変更が無ければ自動バックアップも作られないため、古くても知らせない */}
                {isOld && status === "ONLINE" && <p className={styles.warning}>{t("dashboard.backupOld")}</p>}
                {lastError && (
                    <p className={styles.warning}>
                        {t("dashboard.backupFailed", {reason: getWorldResultMessage(lastError)})}
                    </p>
                )}
                {operation === "BACKUP" && <p className={styles.note} role="status">{t("backup.creating")}</p>}

                {overview.canCreate && (
                    <div>
                        <Button variant="secondary" size="sm" disabled={isBusy} onClick={handleCreate}>
                            <i className="bi bi-archive"></i>
                            {t("backup.create")}
                        </Button>
                    </div>
                )}
            </div>
        );
    };

    return (
        <Card
            title={t("dashboard.backup")}
            actions={<Link to="/server?tab=backups" className={styles.link}>{t("dashboard.openBackups")}</Link>}
        >
            {renderBody()}
        </Card>
    );
}
