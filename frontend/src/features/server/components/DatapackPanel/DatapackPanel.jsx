import {useEffect, useState} from "react";
import {
    addDatapack,
    deleteDatapack,
    fetchDatapacks,
    getDatapackFileUrl,
    setDatapackEnabled,
} from "../../../../api/datapackApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button, LinkButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {requireSize, zipDatapackFolder} from "../../../../utils/datapack.js";
import {getWorldErrorMessage} from "../../../../utils/worldErrors.js";
import styles from "../BackupPanel/BackupPanel.module.css";
import pickerStyles from "../ChangesPanel/ChangesPanel.module.css";

/** データパックの一覧と、追加・ダウンロード・有効と無効の切り替え・削除 */
export default function DatapackPanel({status, operation}) {
    const {t, tRich} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [overview, setOverview] = useState(null);
    const [target, setTarget] = useState(null); // 削除するデータパックの名前
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [reloadKey, setReloadKey] = useState(0);

    // コンソールやサーバーの起動でも有効・無効が変わるため、status の変化に合わせて取り直す
    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchDatapacks();
                if (!ignore) setOverview(data);
            } catch (error) {
                if (!ignore) showError(getWorldErrorMessage(error));
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [status, operation, reloadKey, showError]);

    const reload = () => setReloadKey((key) => key + 1);

    const run = async (action, message) => {
        setIsSubmitting(true);
        try {
            await action();
            showSuccess(message);
        } catch (error) {
            showError(getWorldErrorMessage(error));
        } finally {
            reload();
            setIsSubmitting(false);
        }
    };

    const handleFolder = ({target: input}) => {
        const files = Array.from(input.files);
        input.value = ""; // 同じフォルダを選び直せるようにする
        if (files.length === 0) return;

        const name = files[0].webkitRelativePath.split("/")[0];
        run(async () => addDatapack(await zipDatapackFolder(files)), t("datapacks.added", {name}));
    };

    const handleZip = ({target: input}) => {
        const file = input.files[0];
        input.value = "";
        if (!file) return;

        run(async () => {
            requireSize(file.size);
            await addDatapack(file);
        }, t("datapacks.added", {name: file.name}));
    };

    const handleToggle = ({name, enabled}) => run(
        () => setDatapackEnabled(name, !enabled),
        t(enabled ? "datapacks.disabledDone" : "datapacks.enabledDone", {name}),
    );

    const handleDelete = async () => {
        await run(() => deleteDatapack(target), t("files.deleted", {name: target}));
        setTarget(null);
    };

    const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);
    const datapacks = overview?.datapacks ?? [];

    return (
        <Card
            title={t("datapacks.title")}
            description={t("datapacks.description")}
            padded={false}
            actions={
                <>
                    {overview?.canManage && (
                        <>
                            <label className={pickerStyles.picker} title={t("datapacks.uploadHint")}>
                                <input type="file" webkitdirectory="true" onChange={handleFolder} disabled={isBusy}/>
                                <i className="bi bi-folder2-open"></i> {t("datapacks.uploadFolder")}
                            </label>
                            <label className={pickerStyles.picker} title={t("datapacks.uploadHint")}>
                                <input type="file" accept=".zip" onChange={handleZip} disabled={isBusy}/>
                                <i className="bi bi-upload"></i> {t("datapacks.uploadZip")}
                            </label>
                        </>
                    )}
                    <Button variant="secondary" size="sm" onClick={reload}>
                        <i className="bi bi-arrow-clockwise"></i>
                        {t("datapacks.refresh")}
                    </Button>
                </>
            }
        >
            {datapacks.length === 0 ? (
                <p className={styles.empty}>{overview ? t("datapacks.empty") : t("common.loading")}</p>
            ) : (
                <div className={styles.tallScroll}>
                    <table className={styles.table}>
                        <thead>
                        <tr>
                            <th>{t("fileManager.name")}</th>
                            <th>{t("datapacks.state")}</th>
                            <th></th>
                        </tr>
                        </thead>
                        <tbody>
                        {datapacks.map((pack) => (
                            <tr key={pack.name}>
                                <td>{pack.name}</td>
                                <td>
                                    <Badge variant={pack.enabled ? "success" : "neutral"}>
                                        {t(pack.enabled ? "datapacks.enabled" : "datapacks.disabled")}
                                    </Badge>
                                </td>
                                <td>
                                    <div className={styles.actions}>
                                        {overview.canManage && (
                                            <Button
                                                variant="secondary"
                                                size="sm"
                                                disabled={isBusy}
                                                onClick={() => handleToggle(pack)}
                                            >
                                                {t(pack.enabled ? "datapacks.disable" : "datapacks.enable")}
                                            </Button>
                                        )}
                                        {overview.canDownload && (
                                            <LinkButton
                                                variant="secondary"
                                                size="sm"
                                                href={getDatapackFileUrl(pack.name)}
                                                download
                                            >
                                                <i className="bi bi-download"></i>
                                                {t("common.download")}
                                            </LinkButton>
                                        )}
                                        {overview.canManage && (
                                            <Button
                                                variant="ghost"
                                                size="sm"
                                                disabled={isBusy}
                                                onClick={() => setTarget(pack.name)}
                                                aria-label={t("common.delete")}
                                            >
                                                <i className="bi bi-trash"></i>
                                            </Button>
                                        )}
                                    </div>
                                </td>
                            </tr>
                        ))}
                        </tbody>
                    </table>
                </div>
            )}

            <ExclamationModal
                title={t("datapacks.deleteTitle")}
                isOpen={target !== null}
                confirmDisabled={isBusy}
                onConfirm={handleDelete}
                onCancel={() => setTarget(null)}
                size="sm"
            >
                <p>
                    {tRich("datapacks.deleteConfirm", {name: <strong key="name">{target}</strong>})}
                    {" "}{t("common.irreversible")}
                </p>
            </ExclamationModal>
        </Card>
    );
}
