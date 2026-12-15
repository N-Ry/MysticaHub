import {useEffect, useRef, useState} from "react";
import {createOverride, submitOverride, uploadOverrideFile} from "../../../../api/overrideApi.js";
import {Button, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {fromFolder, fromZip} from "../../../../utils/worldSource.js";
import styles from "../ChangesPanel/ChangesPanel.module.css";

const FORM_ID = "create-override-form";

/** 手元のワールドをフォルダのまま（または ZIP で）送り、全上書きを提案する */
export default function CreateOverrideModal({maxSize, isBusy, run, onClose}) {
    const {t} = useI18n();
    const {showError} = useError();
    const [title, setTitle] = useState("");
    const [comment, setComment] = useState("");
    const [world, setWorld] = useState(null); // 送るワールド（worldSource.js）
    const [progress, setProgress] = useState(null); // 0〜1。送っていない間は null
    const upload = useRef(null);

    const isUploading = progress !== null;
    const isTooLarge = world !== null && world.size > maxSize;

    useEffect(() => () => upload.current?.abort(), []);

    // 送信中にページを離れようとしたら、ブラウザに確認してもらう
    useEffect(() => {
        if (!isUploading) return;

        const handleLeave = (event) => event.preventDefault();
        window.addEventListener("beforeunload", handleLeave);
        return () => window.removeEventListener("beforeunload", handleLeave);
    }, [isUploading]);

    const handleFolder = ({target}) => {
        const files = Array.from(target.files);
        target.value = ""; // 同じフォルダを選び直せるようにする
        if (files.length === 0) return;

        const picked = fromFolder(files);
        if (picked) {
            setWorld(picked);
        } else {
            showError(t("override.wrongFolder"));
        }
    };

    const handleZip = ({target}) => {
        const file = target.files[0];
        target.value = "";
        if (file) setWorld(fromZip(file));
    };

    const handleSubmit = async (event) => {
        event.preventDefault();
        const controller = new AbortController();
        upload.current = controller;
        setProgress(0);

        const isDone = await run(async () => {
            const {id} = await createOverride({title, comment, size: world.size});
            await uploadOverrideFile(id, world, {signal: controller.signal, onProgress: setProgress});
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
                    <SubmitButton form={FORM_ID} disabled={isBusy || isUploading || !world || isTooLarge}>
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
                <div className={styles.field} role="group" aria-labelledby="override-file">
                    <span id="override-file">{t("override.file")}</span>
                    <p className={styles.note}>{t("override.fileHint", {max: formatBytes(maxSize, 0)})}</p>
                    <div className={styles.tools}>
                        <label className={styles.picker}>
                            <input
                                type="file"
                                webkitdirectory="true"
                                onChange={handleFolder}
                                disabled={isUploading}
                            />
                            <i className="bi bi-folder2-open"></i> {t("override.chooseFolder")}
                        </label>
                        <label className={styles.subtlePicker}>
                            <input type="file" accept=".zip" onChange={handleZip} disabled={isUploading}/>
                            {t("override.chooseZip")}
                        </label>
                    </div>
                    {world && (
                        <p className={styles.note} role="status">
                            {t(world.count ? "override.folderSelected" : "override.zipSelected", {
                                name: world.name,
                                count: world.count,
                                size: formatBytes(world.size, 1),
                            })}
                        </p>
                    )}
                </div>
                {isTooLarge && (
                    <p className={styles.rangeError} role="alert">
                        {t("override.tooLarge", {size: formatBytes(world.size, 1)})}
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
