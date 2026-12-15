import {useEffect, useRef, useState} from "react";
import {createOverride, submitOverride, uploadOverrideFile} from "../../../../api/overrideApi.js";
import {Button, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import styles from "../ChangesPanel/ChangesPanel.module.css";

const FORM_ID = "create-override-form";

/** 手元のワールドを ZIP で送り、全上書きを提案する */
export default function CreateOverrideModal({maxSize, isBusy, run, onClose}) {
    const {t} = useI18n();
    const [title, setTitle] = useState("");
    const [comment, setComment] = useState("");
    const [file, setFile] = useState(null);
    const [progress, setProgress] = useState(null); // 0〜1。送っていない間は null
    const upload = useRef(null);

    const isUploading = progress !== null;
    const isTooLarge = file !== null && file.size > maxSize;

    useEffect(() => () => upload.current?.abort(), []);

    // 送信中にページを離れようとしたら、ブラウザに確認してもらう
    useEffect(() => {
        if (!isUploading) return;

        const handleLeave = (event) => event.preventDefault();
        window.addEventListener("beforeunload", handleLeave);
        return () => window.removeEventListener("beforeunload", handleLeave);
    }, [isUploading]);

    const handleSubmit = async (event) => {
        event.preventDefault();
        const controller = new AbortController();
        upload.current = controller;
        setProgress(0);

        const isDone = await run(async () => {
            const {id} = await createOverride({title, comment, size: file.size});
            await uploadOverrideFile(id, file, {signal: controller.signal, onProgress: setProgress});
            await submitOverride(id);
        }, "OVERRIDE_CHECK");

        if (isDone) {
            onClose();
        } else {
            setProgress(null);
        }
    };

    return (
        <Modal
            isOpen
            title={t("override.createTitle")}
            icon="bi-globe-asia-australia"
            closeOnEscape={false}
            onClose={isUploading ? undefined : onClose}
            footer={
                <>
                    <Button variant="secondary" onClick={isUploading ? () => upload.current.abort() : onClose}>
                        {isUploading ? t("override.stopUpload") : t("common.cancel")}
                    </Button>
                    <SubmitButton form={FORM_ID} disabled={isBusy || isUploading || !file || isTooLarge}>
                        {isUploading
                            ? t("override.uploading", {percent: Math.floor(progress * 100)})
                            : t("override.propose")}
                    </SubmitButton>
                </>
            }
        >
            <form id={FORM_ID} className={styles.form} onSubmit={handleSubmit}>
                <ul className={styles.warnings}>
                    <li>{t("override.notes.replace")}</li>
                    <li>{t("override.notes.players")}</li>
                </ul>
                <label className={styles.field}>
                    {t("changes.name")}
                    <input
                        value={title}
                        onChange={(event) => setTitle(event.target.value)}
                        placeholder={t("override.namePlaceholder")}
                        maxLength={100}
                        disabled={isUploading}
                        required
                    />
                </label>
                <label className={styles.field}>
                    {t("override.file")}
                    <input
                        type="file"
                        accept=".zip"
                        onChange={({target}) => setFile(target.files[0] ?? null)}
                        disabled={isUploading}
                        required
                    />
                </label>
                <p className={styles.note}>{t("override.fileHint", {max: formatBytes(maxSize, 0)})}</p>
                {isTooLarge && (
                    <p className={styles.rangeError} role="alert">
                        {t("override.tooLarge", {size: formatBytes(file.size, 1)})}
                    </p>
                )}
                <label className={styles.field}>
                    {t("changes.comment")}
                    <textarea
                        rows="3"
                        value={comment}
                        onChange={(event) => setComment(event.target.value)}
                        placeholder={t("override.commentPlaceholder")}
                        disabled={isUploading}
                    />
                </label>
            </form>
        </Modal>
    );
}
