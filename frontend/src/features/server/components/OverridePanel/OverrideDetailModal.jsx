import {useState} from "react";
import {getOverrideFileUrl, reviewOverride} from "../../../../api/overrideApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {formatWorldVersion} from "../../../../utils/worldVersion.js";
import {getWorldResultMessage} from "../../../../utils/worldErrors.js";
import styles from "../ChangesPanel/ChangesPanel.module.css";

/** 提案の内容と、状態に応じて今できる操作 */
export default function OverrideDetailModal({override, serverVersion, warnings, statusView, isBusy, run, onConfirm, onClose}) {
    const {t, locale} = useI18n();
    const [reviewComment, setReviewComment] = useState("");
    const {can} = override;

    const formatDate = (value) => new Date(value).toLocaleString(locale, {dateStyle: "medium", timeStyle: "short"});

    const review = async (approve) => {
        if (await run(() => reviewOverride(override.id, approve, reviewComment))) onClose();
    };

    const details = [
        [t("override.author"), override.author],
        override.version && [t("override.proposedVersion"), formatWorldVersion(override.version)],
        // 上書きした後や却下した後は、今のサーバーと比べる意味がない
        ["SUBMITTED", "APPROVED"].includes(override.status) && serverVersion
            && [t("override.serverVersion"), formatWorldVersion(serverVersion)],
        [t("backup.size"), formatBytes(override.size, 1)],
        override.submittedAt && [t("override.regionFiles"), override.regionFiles.toLocaleString(locale)],
        override.lastPlayedAt && [t("override.lastPlayedAt"), formatDate(override.lastPlayedAt)],
        override.submittedAt && [t("override.submittedAt"), formatDate(override.submittedAt)],
        override.comment && [t("changes.comment"), override.comment],
        override.reviewer && [t("changes.reviewer"), override.selfApproved
            ? t("override.selfReviewed", {name: override.reviewer})
            : override.reviewer],
        override.reviewedAt && [t("changes.reviewedAt"), formatDate(override.reviewedAt)],
        override.reviewComment && [t("changes.reviewComment"), override.reviewComment],
        override.appliedBy && [t("override.appliedBy"), override.appliedBy],
        override.appliedAt && [t("override.appliedAt"), formatDate(override.appliedAt)],
    ].filter(Boolean);

    return (
        <Modal
            isOpen
            title={override.title}
            icon="bi-globe-asia-australia"
            closeOnEscape={!can.review}
            onClose={onClose}
            footer={
                <>
                    {can.cancel && (
                        <Button
                            variant="ghost"
                            className={styles.footerStart}
                            disabled={isBusy}
                            onClick={() => onConfirm("cancel")}
                        >
                            {t("override.cancel")}
                        </Button>
                    )}
                    {can.review ? (
                        <>
                            <Button variant="secondary" disabled={isBusy} onClick={() => review(false)}>
                                {t("override.reject")}
                            </Button>
                            <Button disabled={isBusy} onClick={() => review(true)}>{t("changes.approve")}</Button>
                        </>
                    ) : (
                        <Button variant="secondary" onClick={onClose}>{t("common.close")}</Button>
                    )}
                    {can.apply && (
                        <Button variant="danger" disabled={isBusy} onClick={() => onConfirm("apply")}>
                            {t("override.apply")}
                        </Button>
                    )}
                </>
            }
        >
            <div className={styles.detail}>
                <div><Badge variant={statusView.variant}>{t(statusView.labelKey)}</Badge></div>

                {override.errorCode && (
                    <div>
                        <p className={styles.rangeError}>{getWorldResultMessage(override.errorCode)}</p>
                        {override.errorDetail && (
                            <p className={styles.note}>{t("override.errorDetail", {detail: override.errorDetail})}</p>
                        )}
                    </div>
                )}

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

                {override.status === "UPLOADING" && (
                    <p className={styles.note}>
                        {t(override.errorCode ? "override.errorNote" : "override.unfinishedNote")}
                    </p>
                )}
                {override.status === "APPLIED" && <p className={styles.note}>{t("override.restoreNote")}</p>}

                {can.download && (
                    <a className={styles.link} href={getOverrideFileUrl(override.id)} download>
                        <i className="bi bi-download"></i> {t("override.download")}
                    </a>
                )}

                {can.review && (
                    <label className={styles.field}>
                        {t("changes.reviewComment")}
                        <textarea
                            rows="3"
                            value={reviewComment}
                            onChange={(event) => setReviewComment(event.target.value)}
                            placeholder={t("override.reviewPlaceholder")}
                        />
                    </label>
                )}
            </div>
        </Modal>
    );
}
