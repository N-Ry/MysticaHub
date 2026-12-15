import {useEffect, useState} from "react";
import styles from "./ServerControls.module.css";
import {fetchServerMetrics, fetchServerStatus, runServer, stopServer} from "../../../../api/serverApi.js";
import {useError} from "../../../../context/ErrorContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {useI18n} from "../../../../i18n/index.js";

const POLL_INTERVAL_MS = 3000;
const EMPTY_METRICS = {cpu: 0, ramUsed: "0.0", ramTotal: "0.0"};

const STATUS_VIEW = {
    ONLINE: {labelKey: "server.online", variant: "success"},
    STARTING: {labelKey: "server.startingStatus", variant: "warning"},
    STOPPING: {labelKey: "server.stopping", variant: "warning"},
    OFFLINE: {labelKey: "server.offline", variant: "danger"},
    CHECKING: {labelKey: "server.checking", variant: "neutral"},
};

export default function ServerControls({status, onStatusChange, operation, onOperationChange}) {
    const {t} = useI18n();
    const {showError} = useError();
    const [loading, setLoading] = useState(false);
    const [metrics, setMetrics] = useState(EMPTY_METRICS);

    const isOnline = status === "ONLINE";
    const isStarting = status === "STARTING";
    const isOffline = status === "OFFLINE";
    // バックアップや反映などの処理中は、サーバー側でも起動と停止を受け付けない
    const isLocked = loading || operation !== "NONE";
    const statusView = STATUS_VIEW[status] ?? STATUS_VIEW.OFFLINE;

    // ステータスと（オンライン時は）メトリクスを定期的に同期する
    useEffect(() => {
        let cancelled = false;

        const syncServerState = async () => {
            try {
                const statusData = await fetchServerStatus();
                const currentStatus = statusData?.status || "OFFLINE";
                if (cancelled) return;
                onStatusChange(currentStatus);
                onOperationChange(statusData?.operation ?? "NONE");

                const nextMetrics = currentStatus === "ONLINE" ? await fetchServerMetrics() : EMPTY_METRICS;
                if (!cancelled) setMetrics(nextMetrics);
            } catch (error) {
                if (cancelled) return;
                showError(getFriendlyErrorMessage(error));
                onStatusChange("OFFLINE");
            }
        };

        syncServerState();
        const intervalId = setInterval(syncServerState, POLL_INTERVAL_MS);

        return () => {
            cancelled = true;
            clearInterval(intervalId);
        };
    }, [onStatusChange, onOperationChange, showError]);

    const runAction = async (action, nextStatus) => {
        setLoading(true);
        try {
            await action();
            onStatusChange(nextStatus);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setLoading(false);
        }
    };

    return (
        <div className={styles.controls}>
            {/* Infos */}
            <div className={styles.infoRow}>
                <div className={styles.infoItem}>
                    <span className={styles.label}>{t("server.status")}</span>
                    <Badge variant={statusView.variant}>{t(statusView.labelKey)}</Badge>
                </div>
                <div className={styles.infoItem}>
                    <span className={styles.label}>CPU</span>
                    <span className={styles.value}>{metrics.cpu}%</span>
                </div>
                <div className={styles.infoItem}>
                    <span className={styles.label}>RAM</span>
                    <span className={styles.value}>{metrics.ramUsed} GB / {metrics.ramTotal} GB</span>
                </div>
            </div>

            {/* Action Buttons */}
            <div className={styles.actionRow}>
                <Button disabled={!isOffline || isLocked} onClick={() => runAction(runServer, "STARTING")}>
                    <i className="bi bi-play-fill"></i>
                    {isStarting ? t("server.starting") : t("server.start")}
                </Button>
                <Button variant="danger" disabled={!(isOnline || isStarting) || isLocked} onClick={() => runAction(stopServer, "STOPPING")}>
                    <i className="bi bi-stop-fill"></i>
                    {t("server.stop")}
                </Button>
                {/* TODO: Restart / Reload の API 接続 */}
                <Button variant="secondary" disabled={!isOnline}>
                    <i className="bi bi-arrow-clockwise"></i>
                    {t("server.restart")}
                </Button>
                <Button variant="secondary" disabled={!isOnline}>
                    <i className="bi bi-arrow-repeat"></i>
                    {t("server.reload")}
                </Button>
            </div>
        </div>
    );
}
