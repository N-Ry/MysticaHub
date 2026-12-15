import {useState} from "react";
import {getChangeImageUrl, getSnapshotUrl, recheckChange, reviewChange} from "../../../../api/changeApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import ChangeCompare from "./ChangeCompare.jsx";
import ChangeWorkspace from "./ChangeWorkspace.jsx";
import styles from "./ChangesPanel.module.css";

/** 申請の内容と、状態に応じて今できる操作 */
export default function ChangeDetailModal({change, statusView, isBusy, run, onConfirm, onClose}) {
    const {t, locale} = useI18n();
    const [reviewComment, setReviewComment] = useState("");
    const [isUploading, setIsUploading] = useState(false);
    const {can} = change;

    const formatDate = (value) => new Date(value).toLocaleString(locale, {dateStyle: "medium", timeStyle: "short"});
    // 作業中に戻った申請では、前回の確認結果は古くなっている
    const hasResult = change.submittedAt && !["RESERVED", "CHECKING"].includes(change.status);

    const review = async (approve) => {
        if (await run(() => reviewChange(change.id, approve, reviewComment))) onClose();
    };

    const warnings = hasResult ? [
        change.conflictChunks > 0 && t("changes.warnings.conflict", {count: change.conflictChunks}),
        change.commandBlocks > 0 && t("changes.warnings.commandBlock", {count: change.commandBlocks}),
        change.outsideChunks > 0 && t("changes.warnings.outside", {count: change.outsideChunks}),
    ].filter(Boolean) : [];

    const details = [
        [t("changes.range"), `${t(`changes.dimensions.${change.dimension}`)} ${t("changes.rangeValue", change)}`],
        [t("changes.author"), change.author],
        hasResult && [t("changes.amount"), t("changes.amountValue", {
            blocks: change.changedBlocks.toLocaleString(locale),
            chunks: change.changedChunks.toLocaleString(locale),
        })],
        hasResult && [t("changes.submittedAt"), formatDate(change.submittedAt)],
        change.comment && [t("changes.comment"), change.comment],
        change.reviewer && [t("changes.reviewer"), change.reviewer],
        change.reviewedAt && [t("changes.reviewedAt"), formatDate(change.reviewedAt)],
        change.reviewComment && [t("changes.reviewComment"), change.reviewComment],
        change.mergedAt && [t("changes.mergedAt"), formatDate(change.mergedAt)],
    ].filter(Boolean);

    return (
        <Modal
            isOpen
            size="lg"
            title={change.title}
            icon="bi-box-seam"
            closeOnEscape={!can.edit && !can.review}
            onClose={isUploading ? undefined : onClose}
            footer={
                <>
                    {can.cancel && (
                        <Button
                            variant="ghost"
                            className={styles.footerStart}
                            disabled={isBusy || isUploading}
                            onClick={() => onConfirm("cancel")}
                        >
                            {t("changes.cancel")}
                        </Button>
                    )}
                    {can.revert && (
                        <Button variant="danger" disabled={isBusy} onClick={() => onConfirm("revert")}>
                            {t("changes.revert")}
                        </Button>
                    )}
                    {can.review && (
                        <>
                            <Button variant="secondary" disabled={isBusy} onClick={() => review(false)}>
                                {t("changes.reject")}
                            </Button>
                            <Button disabled={isBusy} onClick={() => review(true)}>{t("changes.approve")}</Button>
                        </>
                    )}
                    {!can.review && (
                        <Button variant="secondary" disabled={isUploading} onClick={onClose}>{t("common.close")}</Button>
                    )}
                    {can.merge && (
                        <Button disabled={isBusy} onClick={() => onConfirm("merge")}>{t("changes.merge")}</Button>
                    )}
                </>
            }
        >
            <div className={styles.detail}>
                <div><Badge variant={statusView.variant}>{t(statusView.labelKey)}</Badge></div>

                {warnings.length > 0 && (
                    <ul className={styles.warnings}>
                        {warnings.map((warning) => <li key={warning}>{warning}</li>)}
                    </ul>
                )}

                <dl className={styles.details}>
                    {details.map(([label, value]) => (
                        <div key={label}>
                            <dt>{label}</dt>
                            <dd>{value}</dd>
                        </div>
                    ))}
                </dl>

                {hasResult && change.hasPreview && <ChangeCompare change={change}/>}

                {change.images.length > 0 && (
                    <div className={styles.images}>
                        {change.images.map((name) => (
                            <a key={name} href={getChangeImageUrl(change.id, name)} target="_blank" rel="noreferrer">
                                <img src={getChangeImageUrl(change.id, name)} alt={t("changes.screenshot")}/>
                            </a>
                        ))}
                    </div>
                )}

                {can.edit && (
                    <ChangeWorkspace change={change} isBusy={isBusy} run={run} onUploadingChange={setIsUploading}/>
                )}

                {can.recheck && (
                    <div>
                        <Button
                            variant="secondary"
                            size="sm"
                            disabled={isBusy}
                            onClick={() => run(() => recheckChange(change.id), "CHECK")}
                        >
                            <i className="bi bi-arrow-repeat"></i>
                            {t("changes.recheck")}
                        </Button>
                    </div>
                )}

                {!can.edit && can.download && (
                    <a className={styles.link} href={getSnapshotUrl(change.id)} download>
                        <i className="bi bi-download"></i> {t("changes.downloadBase")}
                    </a>
                )}

                {can.review && (
                    <label className={styles.field}>
                        {t("changes.reviewComment")}
                        <textarea
                            rows="3"
                            value={reviewComment}
                            onChange={(event) => setReviewComment(event.target.value)}
                            placeholder={t("changes.reviewPlaceholder")}
                        />
                    </label>
                )}
            </div>
        </Modal>
    );
}
