import {useEffect, useRef, useState} from "react";
import {fetchExports, getExportFileUrl, startExport} from "../../../../api/exportApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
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
    const [excluded, setExcluded] = useState([]); // 最初はすべて選んだ状態にする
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
    const selected = dimensions.map(({id}) => id).filter((id) => !excluded.includes(id));
    const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);

    const toggle = (id) => setExcluded((ids) =>
        ids.includes(id) ? ids.filter((other) => other !== id) : [...ids, id]);

    const handleDownload = async () => {
        setIsSubmitting(true);
        try {
            const {id} = await startExport(selected);
            startedId.current = id;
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
            description={t("worldDownload.description")}
            padded={false}
            actions={
                <Button disabled={isBusy || selected.length === 0} onClick={handleDownload}>
                    <i className="bi bi-download"></i>
                    {t("worldDownload.download")}
                </Button>
            }
        >
            {operation === "EXPORT" && (
                <p className={changeStyles.progress} role="status">
                    <i className="bi bi-hourglass-split"></i>
                    {t("worldDownload.preparing")}
                </p>
            )}

            {dimensions.length === 0 ? (
                <p className={changeStyles.empty}>{t("worldDownload.empty")}</p>
            ) : (
                <div className={styles.body}>
                    <ul className={styles.dimensions}>
                        {dimensions.map(({id, size}) => (
                            <li key={id}>
                                <label>
                                    <input
                                        type="checkbox"
                                        checked={!excluded.includes(id)}
                                        disabled={isBusy}
                                        onChange={() => toggle(id)}
                                    />
                                    {LABEL_KEYS[id] ? t(LABEL_KEYS[id]) : id}
                                    <span>{formatBytes(size, 1)}</span>
                                </label>
                            </li>
                        ))}
                    </ul>
                    {selected.length < dimensions.length && (
                        <p className={changeStyles.note}>{t("worldDownload.partialNote")}</p>
                    )}
                </div>
            )}
        </Card>
    );
}
