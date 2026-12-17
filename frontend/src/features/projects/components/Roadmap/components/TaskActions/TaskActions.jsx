import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import styles from "./TaskActions.module.css";

/** タスクの状態と提出・承認の操作。canReview は、提出されたタスクを承認できる人か */
export default function TaskActions({
                                        node, canReview, isSubmitting,
                                        onChangeStatus, onSubmit, onWithdraw, onApprove, onReturn, onReopen,
                                    }) {
    const {t, locale} = useI18n();
    const {status, deliverables} = node;
    const isAllPublic = deliverables.every(({state}) => state === "PUBLIC");
    const hasAllTags = deliverables.every(({missingTags}) => missingTags.length === 0);
    const hasAllowedExtensions = deliverables.every(({extensionAllowed}) => extensionAllowed);
    const isReady = isAllPublic && hasAllTags && hasAllowedExtensions;
    const canSubmit = deliverables.length > 0 && isReady;

    const getNote = () => {
        if (status === "TODO" && node.canChangeStatus && node.waiting) return t("roadmap.waitingNote");
        if (status === "IN_PROGRESS" && node.canChangeStatus && !canSubmit) {
            if (deliverables.length === 0) return t("roadmap.submitNeedsFile");
            if (!isAllPublic) return t("roadmap.submitNeedsPublic");
            return t(hasAllowedExtensions ? "roadmap.submitNeedsTags" : "roadmap.submitNeedsExtension");
        }
        if (status === "IN_REVIEW" && canReview && !isReady) return t("roadmap.approveBlocked");
        return null;
    };
    const note = getNote();

    const renderButton = (labelKey, onClick, {variant = "primary", disabled = false} = {}) => (
        <Button variant={variant} size="sm" disabled={isSubmitting || disabled} onClick={() => onClick(node)}>
            {t(labelKey)}
        </Button>
    );

    return (
        <div className={styles.actions}>
            {node.submittedBy && (
                <p>{t("roadmap.submittedBy", {
                    name: node.submittedBy.displayName,
                    date: new Date(node.submittedAt).toLocaleString(locale),
                })}</p>
            )}
            {status === "DONE" && node.reviewedBy && (
                <p>{t("roadmap.approvedBy", {
                    name: node.reviewedBy.displayName,
                    date: new Date(node.reviewedAt).toLocaleString(locale),
                })}</p>
            )}

            {node.reviewComment && (
                <div className={styles.comment}>
                    <strong>{t("roadmap.returnedComment", {name: node.reviewedBy?.displayName ?? ""})}</strong>
                    <p>{node.reviewComment}</p>
                </div>
            )}

            <div className={styles.buttons}>
                {status === "TODO" && node.canChangeStatus
                    && renderButton("roadmap.start", () => onChangeStatus(node, "IN_PROGRESS"))}
                {status === "IN_PROGRESS" && node.canChangeStatus && (
                    <>
                        {renderButton("roadmap.submit", onSubmit, {disabled: !canSubmit})}
                        {renderButton("roadmap.stop", () => onChangeStatus(node, "TODO"), {variant: "secondary"})}
                    </>
                )}
                {status === "IN_REVIEW" && canReview && (
                    <>
                        {renderButton("roadmap.approve", onApprove, {disabled: !isReady})}
                        {renderButton("roadmap.returnTask", onReturn, {variant: "secondary"})}
                    </>
                )}
                {status === "IN_REVIEW" && node.canChangeStatus
                    && renderButton("roadmap.withdraw", onWithdraw, {variant: "ghost"})}
                {status === "DONE" && canReview
                    && renderButton("roadmap.reopen", onReopen, {variant: "secondary"})}
            </div>

            {note && <p>{note}</p>}
        </div>
    );
}
