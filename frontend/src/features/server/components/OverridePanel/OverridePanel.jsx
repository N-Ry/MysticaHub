import {useEffect, useRef, useState} from "react";
import {applyOverride, cancelOverride, fetchOverrides} from "../../../../api/overrideApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import UserLink from "../../../../components/common/User/UserLink/UserLink.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {formatWorldVersion} from "../../../../utils/worldVersion.js";
import {getWorldErrorMessage, getWorldResultMessage} from "../../../../utils/worldErrors.js";
import CreateOverrideModal from "./CreateOverrideModal.jsx";
import OverrideDetailModal from "./OverrideDetailModal.jsx";
import {useSelectedId} from "../../useSelectedId.js";
import styles from "../ChangesPanel/ChangesPanel.module.css";

const STATUS_VIEW = {
    UPLOADING: {labelKey: "override.statuses.uploading", variant: "neutral"},
    CHECKING: {labelKey: "override.statuses.checking", variant: "warning"},
    SUBMITTED: {labelKey: "override.statuses.submitted", variant: "warning"},
    APPROVED: {labelKey: "override.statuses.approved", variant: "success"},
    REJECTED: {labelKey: "override.statuses.rejected", variant: "danger"},
    APPLIED: {labelKey: "override.statuses.applied", variant: "success"},
};

// 検査に落ちた提案は UPLOADING のまま errorCode が入る
const ERROR_VIEW = {labelKey: "override.statuses.error", variant: "danger"};

const getStatusView = (override) => override.errorCode ? ERROR_VIEW : STATUS_VIEW[override.status];

const OPERATION_VIEW = {
    OVERRIDE_CHECK: {progressKey: "override.progress.check", doneKey: "override.done.check"},
    OVERRIDE: {progressKey: "override.progress.apply", doneKey: "override.done.apply"},
};

/**
 * ワールド全体の上書きの提案と、管理者による承認・実行。
 * 検査と上書きはサーバー側で進むため、operation の変化に合わせて一覧と結果を取り直す。
 */
export default function OverridePanel({status, operation, onOperationChange}) {
    const {t, tRich, locale} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [overview, setOverview] = useState(null);
    const {selectedId, setSelectedId, requestKey} = useSelectedId("override");
    const [isCreating, setIsCreating] = useState(false);
    const [confirm, setConfirm] = useState(null); // {action: "apply" | "version" | "cancel", override}
    const [typedName, setTypedName] = useState("");
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [reloadKey, setReloadKey] = useState(0);
    const lastFinishedAt = useRef(null);
    const startedHere = useRef(null);

    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchOverrides();
                if (ignore) return;
                setOverview(data);

                const {lastResult} = data;
                const isNew = lastResult && lastResult.finishedAt !== lastFinishedAt.current;
                lastFinishedAt.current = lastResult?.finishedAt ?? null;
                // ほかの人が始めた処理の結果は、一覧に反映するだけで知らせない
                if (!isNew || lastResult.operation !== startedHere.current) return;

                startedHere.current = null;
                if (lastResult.error) {
                    showError(getWorldResultMessage(lastResult.error));
                } else {
                    showSuccess(t(OPERATION_VIEW[lastResult.operation].doneKey));
                }
            } catch (error) {
                if (!ignore) showError(getWorldErrorMessage(error));
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [operation, reloadKey, requestKey, showError, showSuccess, t]);

    /** API を呼び、一覧を取り直す。裏で進む処理を始める場合は startedOperation を渡す */
    const run = async (action, startedOperation) => {
        setIsSubmitting(true);
        try {
            await action();
            if (startedOperation) {
                startedHere.current = startedOperation;
                onOperationChange(startedOperation);
            }
            return true;
        } catch (error) {
            showError(getWorldErrorMessage(error));
            return false;
        } finally {
            setReloadKey((key) => key + 1);
            setIsSubmitting(false);
        }
    };

    const openConfirm = (action, override) => {
        setConfirm({action, override});
        setTypedName("");
    };

    const handleConfirm = async () => {
        const {action, override} = confirm;
        // バージョンが違う場合は、もう一度確認する
        if (action === "apply" && isVersionDifferent(override)) {
            setConfirm({action: "version", override});
            return;
        }

        const acceptedVersion = action === "version" ? overview.serverVersion.dataVersion : null;
        const isDone = action === "cancel"
            ? await run(() => cancelOverride(override.id))
            : await run(() => applyOverride(override.id, typedName, acceptedVersion), "OVERRIDE");

        if (!isDone) return;
        setConfirm(null);
        setSelectedId(null);
    };

    const formatDate = (value) => new Date(value).toLocaleString(locale, {dateStyle: "medium", timeStyle: "short"});

    const isVersionDifferent = ({version}) =>
        Boolean(version && overview.serverVersion && version.dataVersion !== overview.serverVersion.dataVersion);

    const getVersionWarning = ({version}) => {
        const {serverVersion} = overview;
        const isOlder = version.dataVersion < serverVersion.dataVersion;
        return t(isOlder ? "override.warnings.older" : "override.warnings.newer", {
            server: formatWorldVersion(serverVersion),
            proposed: formatWorldVersion(version),
        });
    };

    const getWarnings = (override) => {
        if (!["SUBMITTED", "APPROVED"].includes(override.status)) return [];
        const {serverChangedAt, reservations} = overview;

        return [
            isVersionDifferent(override) && getVersionWarning(override),
            t("override.notes.replace"),
            serverChangedAt && new Date(serverChangedAt) > new Date(override.submittedAt)
                && t("override.warnings.serverChanged", {date: formatDate(serverChangedAt)}),
            override.datapacks.length > 0
                && t("override.warnings.datapacks", {names: override.datapacks.join(", ")}),
            reservations.length > 0 && t("override.warnings.reservations", {
                count: reservations.length,
                names: reservations.map((reservation) => t("changes.titleWithAuthor", reservation)).join(", "),
            }),
        ].filter(Boolean);
    };

    const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);
    const overrides = overview?.overrides ?? [];
    const selected = overrides.find(({id}) => id === selectedId);
    const isApply = confirm?.action === "apply";
    const isVersionCheck = confirm?.action === "version";

    return (
        <Card
            title={t("override.title")}
            description={t("override.description")}
            padded={false}
            actions={overview && (
                <Button
                    variant="secondary"
                    disabled={isBusy || !overview.canPropose}
                    title={overview.canPropose ? undefined : t("worldErrors.alreadyProposed")}
                    onClick={() => setIsCreating(true)}
                >
                    <i className="bi bi-upload"></i>
                    {t("override.create")}
                </Button>
            )}
        >
            {OPERATION_VIEW[operation] && (
                <p className={styles.progress} role="status">
                    <i className="bi bi-hourglass-split"></i>
                    {t(OPERATION_VIEW[operation].progressKey)}
                </p>
            )}

            {overrides.length === 0 ? (
                <p className={styles.empty}>{overview ? t("override.empty") : t("common.loading")}</p>
            ) : (
                <div className={styles.scroll}>
                    <table className={styles.table}>
                        <thead>
                        <tr>
                            <th>{t("changes.name")}</th>
                            <th>{t("override.author")}</th>
                            <th>{t("backup.size")}</th>
                            <th>{t("changes.status")}</th>
                            <th>{t("override.createdAt")}</th>
                        </tr>
                        </thead>
                        <tbody>
                        {overrides.map((override) => {
                            const view = getStatusView(override);

                            return (
                                <tr key={override.id} onClick={() => setSelectedId(override.id)}>
                                    <td>
                                        <button type="button" className={styles.rowTitle}>{override.title}</button>
                                    </td>
                                    <td><UserLink name={override.author} username={override.authorUsername}/></td>
                                    <td>{formatBytes(override.size, 1)}</td>
                                    <td><Badge variant={view.variant}>{t(view.labelKey)}</Badge></td>
                                    <td>{new Date(override.createdAt).toLocaleDateString(locale)}</td>
                                </tr>
                            );
                        })}
                        </tbody>
                    </table>
                </div>
            )}

            {isCreating && (
                <CreateOverrideModal
                    maxSize={overview.maxSize}
                    isBusy={isBusy}
                    run={run}
                    onClose={() => setIsCreating(false)}
                />
            )}

            {selected && !confirm && (
                <OverrideDetailModal
                    key={selected.id}
                    override={selected}
                    serverVersion={overview.serverVersion}
                    warnings={getWarnings(selected)}
                    statusView={getStatusView(selected)}
                    isBusy={isBusy}
                    run={run}
                    onConfirm={(action) => openConfirm(action, selected)}
                    onClose={() => setSelectedId(null)}
                />
            )}

            <ExclamationModal
                title={isApply ? t("override.applyTitle") : t("override.cancelTitle")}
                isOpen={confirm !== null && !isVersionCheck}
                confirmDisabled={isBusy || (isApply && typedName !== overview.worldName)}
                confirmButtonText={isApply ? t("override.apply") : t("override.cancel")}
                cancelButtonText={t("changes.back")}
                onConfirm={handleConfirm}
                onCancel={() => setConfirm(null)}
                size={isApply ? "md" : "sm"}
            >
                <p>
                    {confirm && tRich(isApply ? "override.applyConfirm" : "override.cancelConfirm", {
                        title: <strong key="title">{confirm.override.title}</strong>,
                    })}
                </p>
                {isApply && (
                    <div className={styles.form}>
                        <ul className={styles.warnings}>
                            {getWarnings(confirm.override).map((warning) => <li key={warning}>{warning}</li>)}
                            {status === "ONLINE" && <li>{t("backup.restoreStopNote")}</li>}
                        </ul>
                        <p className={styles.note}>{t("override.backupNote")}</p>
                        <label className={styles.field}>
                            {t("override.typeName", {name: overview.worldName})}
                            <input
                                value={typedName}
                                onChange={(event) => setTypedName(event.target.value)}
                                autoComplete="off"
                                spellCheck="false"
                            />
                        </label>
                    </div>
                )}
            </ExclamationModal>

            {isVersionCheck && (
                <ExclamationModal
                    title={t("override.versionTitle")}
                    isOpen
                    confirmDisabled={isBusy}
                    confirmButtonText={t("override.forceApply")}
                    cancelButtonText={t("changes.back")}
                    onConfirm={handleConfirm}
                    onCancel={() => setConfirm({...confirm, action: "apply"})}
                >
                    <div className={styles.form}>
                        <dl className={styles.versions}>
                            <div>
                                <dt>{t("override.serverVersion")}</dt>
                                <dd>{formatWorldVersion(overview.serverVersion)}</dd>
                            </div>
                            <i className="bi bi-arrow-right" aria-hidden="true"></i>
                            <div>
                                <dt>{t("override.proposedVersion")}</dt>
                                <dd>{formatWorldVersion(confirm.override.version)}</dd>
                            </div>
                        </dl>
                        {isVersionDifferent(confirm.override) && (
                            <ul className={styles.warnings}>
                                <li>{getVersionWarning(confirm.override)}</li>
                            </ul>
                        )}
                        <p>{t("override.versionConfirm")}</p>
                        <p className={styles.note}>{t("override.versionRestoreNote")}</p>
                    </div>
                </ExclamationModal>
            )}
        </Card>
    );
}
