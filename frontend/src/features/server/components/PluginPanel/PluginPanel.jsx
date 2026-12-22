import {useCallback, useEffect, useState} from "react";
import {addPlugin, checkPluginUpdates, deletePlugin, fetchPlugins, getPluginFileUrl} from "../../../../api/pluginApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button, LinkButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {requireSize} from "../../../../utils/datapack.js";
import {getWorldErrorMessage} from "../../../../utils/worldErrors.js";
import tableStyles from "../BackupPanel/BackupPanel.module.css";
import pickerStyles from "../ChangesPanel/ChangesPanel.module.css";
import PluginCatalog from "../PluginCatalog/PluginCatalog.jsx";
import styles from "./PluginPanel.module.css";

/** プラグインの一覧と、追加・ダウンロード・削除。反映はサーバーの再起動後 */
export default function PluginPanel({status, operation}) {
    const {t, tRich} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [overview, setOverview] = useState(null);
    const [target, setTarget] = useState(null); // 削除するプラグイン
    const [withData, setWithData] = useState(false);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [reloadKey, setReloadKey] = useState(0);
    const [isCatalogOpen, setIsCatalogOpen] = useState(false);
    const [updates, setUpdates] = useState(null); // jar の名前ごとの、Modrinth での更新の有無（確認するまで null）
    const [isChecking, setIsChecking] = useState(false);
    const [updateTarget, setUpdateTarget] = useState(null); // 更新先のバージョン

    // 起動・停止で「再起動待ち」が変わるため、status の変化に合わせて取り直す
    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchPlugins();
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

    const closeCatalog = useCallback(() => {
        setIsCatalogOpen(false);
        setUpdateTarget(null);
    }, []);

    const handleInstalled = () => {
        setUpdates(null); // 入れ替わった jar の結果は使えないため、確認し直してもらう
        reload();
    };

    const handleCheckUpdates = async () => {
        setIsChecking(true);
        try {
            const data = await checkPluginUpdates();
            setUpdates(Object.fromEntries(data.plugins.map((update) => [update.file, update])));
            const count = data.plugins.filter(({latest}) => latest).length;
            showSuccess(count > 0 ? t("plugins.updatesFound", {count}) : t("plugins.upToDate"));
        } catch (error) {
            showError(getWorldErrorMessage(error));
        } finally {
            setIsChecking(false);
        }
    };

    const run = async (action, message) => {
        setIsSubmitting(true);
        try {
            await action();
            showSuccess(message);
            return true;
        } catch (error) {
            showError(getWorldErrorMessage(error));
            return false;
        } finally {
            reload();
            setIsSubmitting(false);
        }
    };

    const handleUpload = ({target: input}) => {
        const file = input.files[0];
        input.value = ""; // 同じファイルを選び直せるようにする
        if (!file) return;

        run(async () => {
            requireSize(file.size);
            await addPlugin(file);
        }, t("plugins.added", {name: file.name}));
    };

    const openDelete = (plugin) => {
        setTarget(plugin);
        setWithData(false);
    };

    const handleDelete = async () => {
        const isDone = await run(() => deletePlugin(target.file, withData), t("files.deleted", {name: target.file}));
        if (isDone) setTarget(null);
    };

    const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);
    const isOffline = status === "OFFLINE";
    const plugins = overview?.plugins ?? [];
    const pendingRemovals = overview?.pendingRemovals ?? [];
    const hasPending = pendingRemovals.length > 0 || plugins.some(({pending}) => pending);

    const stateOf = (plugin) => {
        if (plugin.name === null) return {variant: "danger", label: t("plugins.unreadable")};
        if (plugin.pending) return {variant: "warning", label: t("plugins.pending")};
        return overview.running
            ? {variant: "success", label: t("plugins.running")}
            : {variant: "neutral", label: t("plugins.stopped")};
    };

    const renderBody = () => {
        if (!overview) return <p className={tableStyles.empty}>{t("common.loading")}</p>;
        if (!overview.supported) return <p className={tableStyles.empty}>{t("plugins.unsupported")}</p>;
        if (plugins.length === 0) return <p className={tableStyles.empty}>{t("plugins.empty")}</p>;

        return (
            <div className={tableStyles.tallScroll}>
                <table className={tableStyles.table}>
                    <thead>
                    <tr>
                        <th>{t("fileManager.name")}</th>
                        <th>{t("plugins.version")}</th>
                        <th>{t("plugins.state")}</th>
                        <th></th>
                    </tr>
                    </thead>
                    <tbody>
                    {plugins.map((plugin) => {
                        const state = stateOf(plugin);
                        const update = updates?.[plugin.file];

                        return (
                            <tr key={plugin.file}>
                                <td>
                                    <div className={styles.name} title={plugin.description ?? undefined}>
                                        {plugin.name ?? plugin.file}
                                        {update && (
                                            <a
                                                className={styles.external}
                                                href={`https://modrinth.com/plugin/${encodeURIComponent(update.project.slug ?? update.project.id)}`}
                                                target="_blank"
                                                rel="noopener noreferrer"
                                                aria-label={t("pluginCatalog.openModrinth", {name: update.project.title})}
                                                title={t("pluginCatalog.openModrinth", {name: update.project.title})}
                                            >
                                                <i className="bi bi-box-arrow-up-right"></i>
                                            </a>
                                        )}
                                    </div>
                                    {plugin.name !== null && <div className={styles.file}>{plugin.file}</div>}
                                </td>
                                <td>{plugin.version ?? "-"}</td>
                                <td>
                                    <div className={styles.badges}>
                                        <Badge variant={state.variant}>{state.label}</Badge>
                                        {plugin.missingDepends.length > 0 && (
                                            <Badge variant="danger">
                                                {t("plugins.missingDepends", {names: plugin.missingDepends.join(", ")})}
                                            </Badge>
                                        )}
                                        {update?.latest && (
                                            <Badge variant="warning">
                                                {t("plugins.updateAvailable", {
                                                    current: update.currentVersion,
                                                    latest: update.latest.versionNumber,
                                                })}
                                            </Badge>
                                        )}
                                        {update && !update.latest && <Badge variant="neutral">{t("plugins.latest")}</Badge>}
                                    </div>
                                </td>
                                <td>
                                    <div className={tableStyles.actions}>
                                        {overview.canManage && update?.latest && (
                                            <Button
                                                variant="secondary"
                                                size="sm"
                                                disabled={isBusy}
                                                onClick={() => setUpdateTarget(update.latest)}
                                            >
                                                <i className="bi bi-arrow-up-circle"></i>
                                                {t("plugins.update")}
                                            </Button>
                                        )}
                                        {overview.canDownload && (
                                            <LinkButton
                                                variant="secondary"
                                                size="sm"
                                                href={getPluginFileUrl(plugin.file)}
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
                                                onClick={() => openDelete(plugin)}
                                                aria-label={t("common.delete")}
                                            >
                                                <i className="bi bi-trash"></i>
                                            </Button>
                                        )}
                                    </div>
                                </td>
                            </tr>
                        );
                    })}
                    </tbody>
                </table>
            </div>
        );
    };

    return (
        <Card
            title={t("plugins.title")}
            description={t("plugins.description")}
            padded={false}
            actions={
                <>
                    {/* 探すのは Moderator から。入れられるのは Admin だけ */}
                    {overview?.canDownload && overview.supported && (
                        <Button variant="secondary" size="sm" onClick={() => setIsCatalogOpen(true)}>
                            <i className="bi bi-box-seam"></i>
                            {t("pluginCatalog.open")}
                        </Button>
                    )}
                    {overview?.canDownload && overview.supported && plugins.length > 0 && (
                        <Button variant="secondary" size="sm" disabled={isChecking} onClick={handleCheckUpdates}>
                            <i className="bi bi-cloud-check"></i>
                            {isChecking ? t("plugins.checkingUpdates") : t("plugins.checkUpdates")}
                        </Button>
                    )}
                    {overview?.canManage && overview.supported && (
                        <label className={pickerStyles.picker} title={t("plugins.uploadHint")}>
                            <input type="file" accept=".jar" onChange={handleUpload} disabled={isBusy}/>
                            <i className="bi bi-upload"></i> {t("plugins.upload")}
                        </label>
                    )}
                    <Button variant="secondary" size="sm" onClick={reload}>
                        <i className="bi bi-arrow-clockwise"></i>
                        {t("plugins.refresh")}
                    </Button>
                </>
            }
        >
            {overview?.running && hasPending && (
                <div className={styles.notice} role="status">
                    <i className="bi bi-arrow-repeat"></i>
                    <div>
                        <p>{t("plugins.restartNote")}</p>
                        {pendingRemovals.length > 0 && (
                            <p>{t("plugins.pendingRemovals", {names: pendingRemovals.join(", ")})}</p>
                        )}
                    </div>
                </div>
            )}

            {renderBody()}

            <PluginCatalog
                key={updateTarget?.id ?? "search"}
                isOpen={isCatalogOpen || updateTarget !== null}
                onClose={closeCatalog}
                canInstall={overview?.canManage ?? false}
                isBusy={isBusy}
                onInstalled={handleInstalled}
                initialVersion={updateTarget}
            />

            <ExclamationModal
                title={t("plugins.deleteTitle")}
                isOpen={target !== null}
                confirmDisabled={isBusy || (withData && !isOffline)}
                onConfirm={handleDelete}
                onCancel={() => setTarget(null)}
                size="sm"
            >
                <p>
                    {tRich("plugins.deleteConfirm", {name: <strong key="name">{target?.file}</strong>})}
                    {withData && <>{" "}{t("common.irreversible")}</>}
                </p>
                {target?.name && (
                    <>
                        <label className={styles.checkbox}>
                            <input
                                type="checkbox"
                                checked={withData}
                                disabled={!isOffline}
                                onChange={(e) => setWithData(e.target.checked)}
                            />
                            {t("plugins.withData", {name: target.name})}
                        </label>
                        {!isOffline && <p className={styles.hint}>{t("plugins.withDataOffline")}</p>}
                    </>
                )}
            </ExclamationModal>
        </Card>
    );
}
