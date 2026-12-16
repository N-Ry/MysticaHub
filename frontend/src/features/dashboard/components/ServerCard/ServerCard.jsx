import {useState} from "react";
import {Link} from "react-router-dom";
import {runServer, stopServer} from "../../../../api/serverApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {SERVER_STATUS_VIEW} from "../../../../utils/serverStatus.js";
import styles from "./ServerCard.module.css";

export default function ServerCard({server, canOperate, onServerChange}) {
    const {t} = useI18n();
    const {showError} = useError();
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [isStopOpen, setIsStopOpen] = useState(false);

    const {status, operation, metrics, failed} = server;
    const view = SERVER_STATUS_VIEW[status] ?? SERVER_STATUS_VIEW.OFFLINE;
    // バックアップや反映などの処理中は、サーバー側でも起動と停止を受け付けない
    const isLocked = isSubmitting || operation !== "NONE";
    const canStop = ["ONLINE", "STARTING"].includes(status) && !isLocked;

    const run = async (action, nextStatus) => {
        setIsSubmitting(true);
        try {
            await action();
            onServerChange({status: nextStatus, metrics: null});
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsSubmitting(false);
            setIsStopOpen(false);
        }
    };

    return (
        <Card
            title={t("dashboard.server")}
            actions={<Link to="/server" className={styles.link}>{t("dashboard.openServer")}</Link>}
        >
            {failed ? (
                <p className={styles.note}>{t("dashboard.serverUnavailable")}</p>
            ) : (
                <div className={styles.content}>
                    <div className={styles.values}>
                        <Badge variant={view.variant}>{t(view.labelKey)}</Badge>
                        {metrics && (
                            <>
                                <span><span className={styles.label}>CPU</span> {metrics.cpu}%</span>
                                <span>
                                    <span className={styles.label}>RAM</span> {metrics.ramUsed} / {metrics.ramTotal} GB
                                </span>
                            </>
                        )}
                    </div>
                    {metrics && <p className={styles.note}>{t("dashboard.machineLoad")}</p>}
                    {operation !== "NONE" && (
                        <p className={styles.note} role="status">
                            <i className="bi bi-hourglass-split"></i> {t("dashboard.operationRunning")}
                        </p>
                    )}
                    {canOperate && (
                        <div className={styles.actions}>
                            <Button
                                size="sm"
                                disabled={status !== "OFFLINE" || isLocked}
                                onClick={() => run(runServer, "STARTING")}
                            >
                                <i className="bi bi-play-fill"></i>
                                {t("server.start")}
                            </Button>
                            <Button variant="danger" size="sm" disabled={!canStop} onClick={() => setIsStopOpen(true)}>
                                <i className="bi bi-stop-fill"></i>
                                {t("server.stop")}
                            </Button>
                        </div>
                    )}
                </div>
            )}

            <ExclamationModal
                title={t("dashboard.stopTitle")}
                isOpen={isStopOpen}
                confirmDisabled={!canStop}
                confirmButtonText={t("server.stop")}
                onConfirm={() => run(stopServer, "STOPPING")}
                onCancel={() => setIsStopOpen(false)}
                size="sm"
            >
                {t("dashboard.stopConfirm")}
            </ExclamationModal>
        </Card>
    );
}
