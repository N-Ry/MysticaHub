import {useEffect, useRef, useState} from "react";
import {
    deleteServerJar,
    fetchServerVersion,
    fetchVersionPlan,
    rollbackVersion,
    switchVersion,
} from "../../../../api/versionApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal, Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {getWorldErrorMessage, getWorldResultMessage} from "../../../../utils/worldErrors.js";
import tableStyles from "../BackupPanel/BackupPanel.module.css";
import styles from "./VersionPanel.module.css";

const OPERATION_VIEW = {
    VERSION_CHANGE: {progressKey: "version.switching", doneKey: "version.switched"},
    VERSION_ROLLBACK: {progressKey: "version.rollingBack", doneKey: "version.rolledBack"},
};

const STATUS_VIEW = {
    UPDATE: {variant: "warning", labelKey: "version.pluginStatus.update"},
    COMPATIBLE: {variant: "success", labelKey: "version.pluginStatus.compatible"},
    NONE: {variant: "danger", labelKey: "version.pluginStatus.none"},
    UNKNOWN: {variant: "neutral", labelKey: "version.pluginStatus.unknown"},
};

/**
 * Minecraft の本体（Leaf）のバージョンの切り替え。サーバーの停止中のみ。
 * 処理はサーバー側で進むため、operation の変化に合わせて状態と結果を取り直す
 */
export default function VersionPanel({status, operation, onOperationChange}) {
    const {t, tRich, locale} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [overview, setOverview] = useState(null);
    const [switchTarget, setSwitchTarget] = useState(null); // 切り替え先の Leaf
    const [confirm, setConfirm] = useState(null); // {action: "rollback"} | {action: "delete", jar}
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [reloadKey, setReloadKey] = useState(0);
    const lastFinishedAt = useRef(undefined);

    // 起動・停止で切り替えられるかが変わるため、status の変化でも取り直す
    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchServerVersion();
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
    }, [status, operation, reloadKey, showError, showSuccess, t]);

    const run = async (action) => {
        setIsSubmitting(true);
        try {
            await action();
            return true;
        } catch (error) {
            showError(getWorldErrorMessage(error));
            return false;
        } finally {
            setIsSubmitting(false);
        }
    };

    const handleSwitch = async (pluginVersionIds) => {
        const isDone = await run(async () => {
            await switchVersion(switchTarget.minecraftVersion, pluginVersionIds);
            onOperationChange("VERSION_CHANGE");
        });
        if (isDone) setSwitchTarget(null);
    };

    const handleConfirm = async () => {
        const isDone = await run(async () => {
            if (confirm.action === "rollback") {
                await rollbackVersion();
                onOperationChange("VERSION_ROLLBACK");
            } else {
                await deleteServerJar(confirm.jar.file);
                setReloadKey((key) => key + 1);
                showSuccess(t("files.deleted", {name: confirm.jar.file}));
            }
        });
        if (isDone) setConfirm(null);
    };

    const formatDate = (value) => new Date(value).toLocaleString(locale, {dateStyle: "medium", timeStyle: "short"});

    const isBusy = isSubmitting || operation !== "NONE" || !overview?.stopped;
    const canManage = overview?.canManage ?? false;
    const current = overview?.current;
    const lastSwitch = overview?.lastSwitch;

    const renderAvailable = () => {
        if (overview.available === null) return <p className={tableStyles.empty}>{t("version.sourceUnavailable")}</p>;
        if (overview.available.length === 0) return <p className={tableStyles.empty}>{t("version.upToDate")}</p>;

        return (
            <table className={tableStyles.table}>
                <thead>
                <tr>
                    <th>{t("version.minecraftVersion")}</th>
                    <th>{t("version.build")}</th>
                    <th>{t("version.published")}</th>
                    <th></th>
                </tr>
                </thead>
                <tbody>
                {overview.available.map((release) => (
                    <tr key={release.fileName}>
                        <td>
                            <span className={styles.version}>{release.minecraftVersion}</span>
                            {release.sameVersion && <Badge variant="neutral">{t("version.newBuild")}</Badge>}
                        </td>
                        <td>{release.build}</td>
                        <td>{release.publishedAt ? formatDate(release.publishedAt) : "-"}</td>
                        <td>
                            <div className={tableStyles.actions}>
                                {canManage && (
                                    <Button size="sm" disabled={isBusy} onClick={() => setSwitchTarget(release)}>
                                        {t("version.switch")}
                                    </Button>
                                )}
                            </div>
                        </td>
                    </tr>
                ))}
                </tbody>
            </table>
        );
    };

    const renderBody = () => {
        if (!overview) return <p className={tableStyles.empty}>{t("common.loading")}</p>;

        return (
            <>
                <dl className={styles.summary}>
                    <div>
                        <dt>{t("version.current")}</dt>
                        <dd>
                            {current
                                ? <>
                                    <span className={styles.version}>{current.minecraftVersion ?? "-"}</span>
                                    <span className={styles.file}>{current.file}</span>
                                </>
                                : <Badge variant="danger">{t("version.noCurrent")}</Badge>}
                        </dd>
                    </div>
                    <div>
                        <dt>{t("version.world")}</dt>
                        <dd>{overview.world ? overview.world.name ?? "-" : t("version.noWorld")}</dd>
                    </div>
                    <div>
                        <dt>{t("version.java")}</dt>
                        <dd>{overview.javaVersion}</dd>
                    </div>
                </dl>

                {canManage && !overview.stopped && (
                    <p className={styles.notice} role="status">
                        <i className="bi bi-info-circle"></i> {t("version.stopFirst")}
                    </p>
                )}

                {lastSwitch && (
                    <div className={styles.rollback}>
                        <div>
                            <p className={styles.rollbackTitle}>
                                {t("version.lastSwitch", {
                                    from: lastSwitch.fromVersion ?? lastSwitch.fromFile,
                                    to: lastSwitch.toVersion ?? "-",
                                })}
                            </p>
                            <p className={styles.file}>{formatDate(lastSwitch.at)}</p>
                        </div>
                        {canManage && (
                            <Button variant="secondary" size="sm" disabled={isBusy}
                                    onClick={() => setConfirm({action: "rollback"})}>
                                <i className="bi bi-arrow-counterclockwise"></i>
                                {t("version.rollback")}
                            </Button>
                        )}
                    </div>
                )}

                <h5 className={styles.heading}>{t("version.available")}</h5>
                {renderAvailable()}

                <h5 className={styles.heading}>{t("version.jars")}</h5>
                <table className={tableStyles.table}>
                    <tbody>
                    {overview.jars.map((jar) => {
                        const isRollbackTarget = lastSwitch?.fromFile === jar.file;

                        return (
                            <tr key={jar.file}>
                                <td>
                                    <span className={styles.version}>{jar.minecraftVersion ?? "-"}</span>
                                    <span className={styles.file}>{jar.file}</span>
                                </td>
                                <td>{formatBytes(jar.size, 1)}</td>
                                <td>
                                    {jar.current && <Badge variant="success">{t("version.inUse")}</Badge>}
                                    {isRollbackTarget && <Badge variant="neutral">{t("version.rollbackTarget")}</Badge>}
                                </td>
                                <td>
                                    <div className={tableStyles.actions}>
                                        {canManage && !jar.current && !isRollbackTarget && (
                                            <Button
                                                variant="ghost"
                                                size="sm"
                                                disabled={isSubmitting || operation !== "NONE"}
                                                onClick={() => setConfirm({action: "delete", jar})}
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
            </>
        );
    };

    const isRollback = confirm?.action === "rollback";

    return (
        <Card title={t("version.title")} description={t("version.description")} padded={false}>
            {OPERATION_VIEW[operation] && (
                <p className={tableStyles.progress} role="status">
                    <i className="bi bi-hourglass-split"></i>
                    {t(OPERATION_VIEW[operation].progressKey)}
                </p>
            )}

            <div className={styles.body}>{renderBody()}</div>

            {switchTarget && (
                <SwitchModal
                    target={switchTarget}
                    current={current}
                    isBusy={isBusy}
                    onConfirm={handleSwitch}
                    onClose={() => setSwitchTarget(null)}
                />
            )}

            <ExclamationModal
                title={isRollback ? t("version.rollbackTitle") : t("version.deleteTitle")}
                isOpen={confirm !== null}
                confirmDisabled={isRollback ? isBusy : isSubmitting}
                confirmButtonText={isRollback ? t("version.rollback") : t("common.delete")}
                onConfirm={handleConfirm}
                onCancel={() => setConfirm(null)}
                size="sm"
            >
                {isRollback ? (
                    <>
                        <p>{t("version.rollbackConfirm", {
                            from: lastSwitch?.toVersion ?? "-",
                            to: lastSwitch?.fromVersion ?? lastSwitch?.fromFile,
                        })}</p>
                        <ul className={tableStyles.notes}>
                            {lastSwitch?.backup && <li>{t("version.rollbackWorldNote", {date: formatDate(lastSwitch.at)})}</li>}
                            <li>{t("version.rollbackPluginsNote")}</li>
                            <li>{t("backup.restoreSafetyNote")}</li>
                        </ul>
                    </>
                ) : (
                    <>
                        <p>{tRich("version.deleteConfirm", {name: <strong key="name">{confirm?.jar?.file}</strong>})}</p>
                        <p>{t("common.irreversible")}</p>
                    </>
                )}
            </ExclamationModal>
        </Card>
    );
}

/** 切り替える前の確認。入っているプラグインの対応状況を調べ、一緒に入れ替えるものを選ぶ */
function SwitchModal({target, current, isBusy, onConfirm, onClose}) {
    const {t} = useI18n();
    const {showError} = useError();
    const [plan, setPlan] = useState(null);
    const [selected, setSelected] = useState([]); // 一緒に入れ替えるプラグインの、Modrinth のバージョン ID
    const [isFailed, setIsFailed] = useState(false);

    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchVersionPlan(target.minecraftVersion);
                if (ignore) return;
                setPlan(data);
                // 入れ替えれば使えるものは、最初から一緒に入れ替える側にしておく
                setSelected((data.plugins ?? []).filter(({status}) => status === "UPDATE").map(({update}) => update.id));
            } catch (error) {
                if (ignore) return;
                setIsFailed(true);
                showError(getWorldErrorMessage(error));
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [target.minecraftVersion, showError]);

    const toggle = (id, isChecked) =>
        setSelected((ids) => isChecked ? [...ids, id] : ids.filter((other) => other !== id));

    const renderPlugins = () => {
        if (plan.plugins === null) {
            return <p className={styles.warning}><i className="bi bi-exclamation-triangle"></i> {t("version.pluginsUnchecked")}</p>;
        }
        if (plan.plugins.length === 0) return <p className={styles.file}>{t("version.noPlugins")}</p>;

        return (
            <ul className={styles.plugins}>
                {plan.plugins.map((plugin) => {
                    const view = STATUS_VIEW[plugin.status];
                    const id = plugin.update?.id;

                    return (
                        <li key={plugin.file}>
                            <label className={styles.checkbox}>
                                <input
                                    type="checkbox"
                                    checked={id !== undefined && selected.includes(id)}
                                    disabled={id === undefined}
                                    onChange={(e) => toggle(id, e.target.checked)}
                                />
                                <span className={styles.version}>{plugin.project?.title ?? plugin.name ?? plugin.file}</span>
                                <span className={styles.file}>
                                    {plugin.update
                                        ? `${plugin.currentVersion} → ${plugin.update.versionNumber}`
                                        : plugin.currentVersion ?? plugin.file}
                                </span>
                            </label>
                            <Badge variant={view.variant}>{t(view.labelKey)}</Badge>
                        </li>
                    );
                })}
            </ul>
        );
    };

    const hasUnsupported = plan?.plugins?.some(({status}) => status === "NONE");

    return (
        <Modal
            title={t("version.switchTitle", {version: target.minecraftVersion})}
            icon="bi-layers"
            isOpen
            onClose={onClose}
            footer={
                <>
                    <Button variant="secondary" onClick={onClose}>{t("common.cancel")}</Button>
                    <Button onClick={() => onConfirm(selected)} disabled={!plan || isBusy}>
                        {t("version.switch")}
                    </Button>
                </>
            }
        >
            {isFailed && <p className={styles.file}>{t("version.planFailed")}</p>}
            {!plan && !isFailed && <p className={styles.file}>{t("common.loading")}</p>}
            {plan && (
                <div className={styles.plan}>
                    <p>{t("version.switchSummary", {
                        from: current?.minecraftVersion ?? "-",
                        to: target.minecraftVersion,
                        build: target.build,
                    })}</p>
                    <ul className={tableStyles.notes}>
                        {!target.sameVersion && <li>{t("version.convertNote")}</li>}
                        <li>{t("version.backupNote")}</li>
                        <li>{t("version.rollbackNote")}</li>
                    </ul>

                    <h5 className={styles.heading}>{t("version.plugins")}</h5>
                    {renderPlugins()}
                    {hasUnsupported && (
                        <p className={styles.warning}><i className="bi bi-exclamation-triangle"></i> {t("version.unsupportedWarning")}</p>
                    )}
                </div>
            )}
        </Modal>
    );
}
