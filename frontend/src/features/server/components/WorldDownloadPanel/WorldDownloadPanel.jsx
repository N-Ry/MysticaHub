import {useEffect, useRef, useState} from "react";
import {fetchExports, getExportFileUrl, startExport} from "../../../../api/exportApi.js";
import {Button, LinkButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {getWorldErrorMessage, getWorldResultMessage} from "../../../../utils/worldErrors.js";
import changeStyles from "../ChangesPanel/ChangesPanel.module.css";
import styles from "./WorldDownloadPanel.module.css";

const LABEL_KEYS = {
    "minecraft:overworld": "changes.dimensions.OVERWORLD",
    "minecraft:the_nether": "changes.dimensions.THE_NETHER",
    "minecraft:the_end": "changes.dimensions.THE_END",
};

const formatOption = (label, size) => `${label} (${formatBytes(size, 1)})`;

function download(url) {
    const link = document.createElement("a");
    link.href = url;
    link.download = "";
    document.body.append(link);
    link.click();
    link.remove();
}

/**
 * 今のワールドから、選んだディメンションをダウンロードする。
 * ZIP はサーバー側で作るため、operation の変化に合わせて結果を取り直し、できたら受け取る。
 */
export default function WorldDownloadPanel({status, operation, onOperationChange}) {
    const {t} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [overview, setOverview] = useState(null);
    const [dimension, setDimension] = useState(""); // 空ならすべて
    const [readyId, setReadyId] = useState(null); // 受け取れるようになった ZIP
    const [isSubmitting, setIsSubmitting] = useState(false);
    const lastFinishedAt = useRef(null);
    const startedId = useRef(null);

    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchExports();
                if (ignore) return;
                setOverview(data);

                const result = data.lastResult;
                const isNew = result && result.finishedAt !== lastFinishedAt.current;
                lastFinishedAt.current = result?.finishedAt ?? null;
                if (!isNew || result.operation !== "EXPORT" || !startedId.current) return;

                const id = startedId.current;
                startedId.current = null;
                if (result.error) {
                    showError(getWorldResultMessage(result.error));
                } else {
                    // 続けて使うとブラウザーに止められることがあるため、押して受け取れるボタンも出す
                    setReadyId(id);
                    download(getExportFileUrl(id));
                    showSuccess(t("worldDownload.ready"));
                }
            } catch (error) {
                if (!ignore) showError(getWorldErrorMessage(error));
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [operation, showError, showSuccess, t]);

    if (!overview?.canDownload) return null;

    const {dimensions} = overview;
    const totalSize = dimensions.reduce((sum, {size}) => sum + size, 0);
    const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);

    const handleDownload = async () => {
        setIsSubmitting(true);
        try {
            const {id} = await startExport(dimension ? [dimension] : dimensions.map(({id}) => id));
            startedId.current = id;
            setReadyId(null);
            onOperationChange("EXPORT");
        } catch (error) {
            showError(getWorldErrorMessage(error));
        } finally {
            setIsSubmitting(false);
        }
    };

    return (
        <Card
            title={t("worldDownload.title")}
            padded={false}
            actions={
                <>
                    <select
                        className={styles.select}
                        aria-label={t("worldDownload.dimension")}
                        value={dimension}
                        disabled={isBusy || dimensions.length === 0}
                        onChange={(e) => setDimension(e.target.value)}
                    >
                        <option value="">{formatOption(t("worldDownload.all"), totalSize)}</option>
                        {dimensions.map(({id, size}) => (
                            <option key={id} value={id}>
                                {formatOption(LABEL_KEYS[id] ? t(LABEL_KEYS[id]) : id, size)}
                            </option>
                        ))}
                    </select>
                    <Button disabled={isBusy || dimensions.length === 0} onClick={handleDownload}>
                        <i className="bi bi-download"></i>
                        {t("worldDownload.download")}
                    </Button>
                </>
            }
        >
            {operation === "EXPORT" && (
                <p className={changeStyles.progress} role="status">
                    <i className="bi bi-hourglass-split"></i>
                    {t("worldDownload.preparing")}
                </p>
            )}

            {readyId && (
                <div className={`${changeStyles.progress} ${styles.ready}`} role="status">
                    <i className="bi bi-check-circle"></i>
                    <span>{t("worldDownload.readyNote")}</span>
                    <LinkButton variant="secondary" size="sm" href={getExportFileUrl(readyId)} download>
                        <i className="bi bi-download"></i>
                        {t("common.download")}
                    </LinkButton>
                </div>
            )}

            {dimensions.length === 0 ? (
                <p className={changeStyles.empty}>{t("worldDownload.empty")}</p>
            ) : (
                <p className={styles.note}>
                    {t("worldDownload.description")}
                    {dimension && <strong>{t("worldDownload.partialNote")}</strong>}
                </p>
            )}
        </Card>
    );
}
