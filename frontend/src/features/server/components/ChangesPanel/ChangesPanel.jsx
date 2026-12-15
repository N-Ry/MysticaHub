import {useEffect, useRef, useState} from "react";
import {cancelChange, fetchChanges, mergeChanges, revertChange} from "../../../../api/changeApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getWorldErrorMessage, getWorldResultMessage} from "../../../../utils/worldErrors.js";
import ChangeDetailModal from "./ChangeDetailModal.jsx";
import CreateChangeModal from "./CreateChangeModal.jsx";
import styles from "./ChangesPanel.module.css";

const STATUS_VIEW = {
    RESERVED: {labelKey: "changes.statuses.reserved", variant: "neutral"},
    REJECTED: {labelKey: "changes.statuses.rejected", variant: "danger"},
    CHECKING: {labelKey: "changes.statuses.checking", variant: "warning"},
    SUBMITTED: {labelKey: "changes.statuses.submitted", variant: "warning"},
    APPROVED: {labelKey: "changes.statuses.approved", variant: "success"},
    MERGED: {labelKey: "changes.statuses.merged", variant: "success"},
    REVERTED: {labelKey: "changes.statuses.reverted", variant: "neutral"},
};

const OPERATION_VIEW = {
    SNAPSHOT: {progressKey: "changes.progress.snapshot", doneKey: "changes.done.snapshot"},
    CHECK: {progressKey: "changes.progress.check", doneKey: "changes.done.check"},
    MERGE: {progressKey: "changes.progress.merge", doneKey: "changes.done.merge"},
    REVERT: {progressKey: "changes.progress.revert", doneKey: "changes.done.revert"},
};

const CONFIRM_VIEW = {
    merge: {titleKey: "changes.mergeTitle", textKey: "changes.mergeConfirm", buttonKey: "changes.merge"},
    revert: {titleKey: "changes.revertTitle", textKey: "changes.revertConfirm", buttonKey: "changes.revert"},
    cancel: {titleKey: "changes.cancelTitle", textKey: "changes.cancelConfirm", buttonKey: "changes.cancel"},
};

function getStatusView(change) {
    const isRejected = change.status === "RESERVED" && change.reviewedAt;
    return STATUS_VIEW[isRejected ? "REJECTED" : change.status];
}

/**
 * 手元で作業した範囲の申請と、承認・反映。
 * 時間のかかる処理はサーバー側で進むため、operation の変化に合わせて一覧と結果を取り直す。
 */
export default function ChangesPanel({status, operation, onOperationChange}) {
    const {t, locale} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [changes, setChanges] = useState(null);
    const [selectedId, setSelectedId] = useState(null);
    const [isCreating, setIsCreating] = useState(false);
    const [confirm, setConfirm] = useState(null); // {action: "merge" | "revert" | "cancel", targets}
    const [mergeIds, setMergeIds] = useState([]);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [reloadKey, setReloadKey] = useState(0);
    const lastFinishedAt = useRef(null);
    const startedHere = useRef(null);

    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const {changes: list, lastResult} = await fetchChanges();
                if (ignore) return;
                setChanges(list);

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
    }, [operation, reloadKey, showError, showSuccess, t]);

    /** API を呼び、一覧を取り直す。裏で進む処理を始める場合は startedOperation を渡す */
    const run = async (action, startedOperation) => {
        setIsSubmitting(true);
        try {
            await action();
            if (startedOperation) {
                startedHere.current = startedOperation;
                onOperationChange(startedOperation);
            }
            setReloadKey((key) => key + 1);
            return true;
        } catch (error) {
            showError(getWorldErrorMessage(error));
            return false;
        } finally {
            setIsSubmitting(false);
        }
    };

    const openConfirm = (action, targets) => {
        setConfirm({action, targets});
        setMergeIds(targets.map(({id}) => id));
    };

    const handleConfirm = async () => {
        const {action, targets: [target]} = confirm;
        let isDone;
        if (action === "merge") {
            isDone = await run(() => mergeChanges(mergeIds), "MERGE");
        } else if (action === "revert") {
            isDone = await run(() => revertChange(target.id), "REVERT");
        } else {
            isDone = await run(() => cancelChange(target.id));
        }

        if (!isDone) return;
        setConfirm(null);
        setSelectedId(null);
    };

    const toggleMergeId = (id) => setMergeIds((ids) =>
        ids.includes(id) ? ids.filter((other) => other !== id) : [...ids, id]);

    const isBusy = isSubmitting || operation !== "NONE" || !["ONLINE", "OFFLINE"].includes(status);
    const selected = changes?.find(({id}) => id === selectedId);
    const mergeable = changes?.filter(({can}) => can.merge) ?? [];
    const confirmView = confirm && CONFIRM_VIEW[confirm.action];

    return (
        <Card
            title={t("changes.title")}
            description={t("changes.description")}
            padded={false}
            actions={
                <>
                    {mergeable.length > 0 && (
                        <Button variant="secondary" disabled={isBusy} onClick={() => openConfirm("merge", mergeable)}>
                            <i className="bi bi-box-arrow-in-down"></i>
                            {t("changes.mergeApproved", {count: mergeable.length})}
                        </Button>
                    )}
                    <Button onClick={() => setIsCreating(true)}>
                        <i className="bi bi-plus-lg"></i>
                        {t("changes.create")}
                    </Button>
                </>
            }
        >
            {OPERATION_VIEW[operation] && (
                <p className={styles.progress} role="status">
                    <i className="bi bi-hourglass-split"></i>
                    {t(OPERATION_VIEW[operation].progressKey)}
                </p>
            )}

            {!changes?.length ? (
                <p className={styles.empty}>{changes ? t("changes.empty") : t("common.loading")}</p>
            ) : (
                <div className={styles.scroll}>
                    <table className={styles.table}>
                        <thead>
                        <tr>
                            <th>{t("changes.name")}</th>
                            <th>{t("changes.range")}</th>
                            <th>{t("changes.author")}</th>
                            <th>{t("changes.status")}</th>
                            <th>{t("changes.createdAt")}</th>
                        </tr>
                        </thead>
                        <tbody>
                        {changes.map((change) => {
                            const view = getStatusView(change);

                            return (
                                <tr key={change.id} onClick={() => setSelectedId(change.id)}>
                                    <td>
                                        <button type="button" className={styles.rowTitle}>{change.title}</button>
                                    </td>
                                    <td>
                                        {t(`changes.dimensions.${change.dimension}`)}{" "}
                                        <span className={styles.range}>{t("changes.rangeValue", change)}</span>
                                    </td>
                                    <td>{change.author}</td>
                                    <td><Badge variant={view.variant}>{t(view.labelKey)}</Badge></td>
                                    <td>{new Date(change.createdAt).toLocaleDateString(locale)}</td>
                                </tr>
                            );
                        })}
                        </tbody>
                    </table>
                </div>
            )}

            {isCreating && (
                <CreateChangeModal
                    changes={changes ?? []}
                    onClose={() => setIsCreating(false)}
                    onCreated={(id) => {
                        setReloadKey((key) => key + 1);
                        setIsCreating(false);
                        setSelectedId(id);
                    }}
                />
            )}

            {selected && !confirm && (
                <ChangeDetailModal
                    key={selected.id}
                    change={selected}
                    statusView={getStatusView(selected)}
                    isBusy={isBusy}
                    run={run}
                    onConfirm={(action) => openConfirm(action, [selected])}
                    onClose={() => setSelectedId(null)}
                />
            )}

            <ExclamationModal
                title={confirmView && t(confirmView.titleKey)}
                isOpen={confirm !== null}
                confirmDisabled={isBusy || mergeIds.length === 0}
                confirmButtonText={confirmView && t(confirmView.buttonKey)}
                cancelButtonText={t("changes.back")}
                onConfirm={handleConfirm}
                onCancel={() => setConfirm(null)}
                size="sm"
            >
                <p>{confirmView && t(confirmView.textKey)}</p>
                {confirm?.action === "merge" ? (
                    <ul className={styles.targets}>
                        {confirm.targets.map((change) => (
                            <li key={change.id}>
                                <label>
                                    <input
                                        type="checkbox"
                                        checked={mergeIds.includes(change.id)}
                                        onChange={() => toggleMergeId(change.id)}
                                    />
                                    {t("changes.titleWithAuthor", change)}
                                </label>
                            </li>
                        ))}
                    </ul>
                ) : (
                    <p><strong>{confirm?.targets[0].title}</strong></p>
                )}
                {confirm && confirm.action !== "cancel" && status === "ONLINE" && (
                    <p className={styles.note}>{t("changes.stopNote")}</p>
                )}
            </ExclamationModal>
        </Card>
    );
}
