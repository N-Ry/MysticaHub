import {useEffect, useState} from "react";
import styles from "./WorldMapModal.module.css";
import {checkWorldMap, WORLD_MAP_URL} from "../../../../api/worldMapApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";

/** BlueMap の地図。閉じている間は描画と通信を止めるため、開くときだけ描画すること */
export default function WorldMapModal({serverStatus, onClose}) {
    const {t} = useI18n();
    const [view, setView] = useState({state: "checking"}); // checking, ready, failed
    const [attempt, setAttempt] = useState(0);

    const isReady = view.state === "ready";

    // 開いたままサーバーが起動したときも、つなぎ直す
    useEffect(() => {
        if (isReady) return;
        let cancelled = false;

        checkWorldMap()
            .then(() => {
                if (!cancelled) setView({state: "ready"});
            })
            .catch((error) => {
                if (!cancelled) setView({state: "failed", error});
            });

        return () => {
            cancelled = true;
        };
    }, [isReady, serverStatus, attempt]);

    const retry = () => {
        setView({state: "checking"});
        setAttempt((current) => current + 1);
    };

    return (
        <Modal isOpen size="full" padded={false} title={t("server.map.open")} icon="bi-map" onClose={onClose}>
            {isReady ? (
                <iframe
                    className={styles.frame}
                    src={WORLD_MAP_URL}
                    title={t("server.map.open")}
                    allow="fullscreen"
                />
            ) : (
                <div className={styles.message} role="status">
                    {view.state === "checking" ? t("common.loading") : (
                        <>
                            <i className={`bi bi-map ${styles.icon}`}></i>
                            <strong className={styles.title}>{t("server.map.unavailable")}</strong>
                            <p className={styles.hint}>
                                {view.error.status === 503
                                    ? t("server.map.unavailableHint")
                                    : getFriendlyErrorMessage(view.error)}
                            </p>
                            <Button variant="secondary" onClick={retry}>
                                <i className="bi bi-arrow-clockwise"></i>
                                {t("server.map.retry")}
                            </Button>
                        </>
                    )}
                </div>
            )}
        </Modal>
    );
}
