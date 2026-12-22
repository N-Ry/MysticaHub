import {useState} from "react";
import {addFileVersion} from "../../../../api/fileApi.js";
import {Button, CancelButton, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import UploadForm from "../../../../components/common/Form/UploadForm/UploadForm.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {getUploadErrorKey, PREVIEWABLE_EXTENSIONS} from "../../../../utils/fileType.js";
import styles from "./VersionUploadModal.module.css";

const FORM_ID = "version-upload-form";
const MAX_TEXT_LENGTH = 255;
const MAX_VERSION = 999_999; // ver. 999.999

/**
 * 既存のファイルの新しい版を投稿するモーダル。latest は閲覧できる中で最新の版。
 * 投稿に成功すると、登録されたファイルを onUploaded に渡す
 */
export default function VersionUploadModal({latest, onClose, onUploaded}) {
    const {t} = useI18n();
    const {showError} = useError();
    // 次の版は、最新の版のマイナーバージョンを 1 つ上げた番号にしておく
    const next = Math.min((latest.version ?? 0) + 1, MAX_VERSION);

    const [file, setFile] = useState(null);
    const [name, setName] = useState(latest.name);
    const [major, setMajor] = useState(String(Math.trunc(next / 1000)));
    const [minor, setMinor] = useState(String(next % 1000));
    const [comment, setComment] = useState("");
    const [isUploading, setIsUploading] = useState(false);

    const validateFile = (selected) => {
        const errorKey = getUploadErrorKey(selected);
        if (errorKey) {
            showError(t(errorKey));
        }
        return errorKey === null;
    };

    const handleSubmit = async (event) => {
        event.preventDefault();
        if (!file) return;

        try {
            setIsUploading(true);
            onUploaded(await addFileVersion(latest.id, file, {
                name,
                version: Number(major) * 1000 + Number(minor),
                comment,
            }));
        } catch (error) {
            showError(error.status === 409 ? t("files.versions.conflict") : getFriendlyErrorMessage(error));
            setIsUploading(false);
        }
    };

    return (
        <Modal
            isOpen
            title={t("files.versions.add")}
            icon="bi-file-earmark-arrow-up"
            onClose={isUploading ? undefined : onClose}
            closeOnEscape={!isUploading}
            footer={(
                <>
                    <CancelButton onClick={onClose} disabled={isUploading}>{t("common.cancel")}</CancelButton>
                    <SubmitButton form={FORM_ID} disabled={!file || isUploading}>
                        {isUploading ? t("files.versions.posting") : t("files.versions.submit")}
                    </SubmitButton>
                </>
            )}
        >
            <form id={FORM_ID} className={styles.form} onSubmit={handleSubmit}>
                <p className={styles.hint}>{t("files.versions.inheritHint")}</p>

                {file ? (
                    <div className={styles.selected}>
                        <i className="bi bi-file-earmark" aria-hidden="true"></i>
                        <span className={styles.selectedName}>{file.name}</span>
                        <span className={styles.selectedSize}>{formatBytes(file.size)}</span>
                        <Button variant="secondary" size="sm" onClick={() => setFile(null)} disabled={isUploading}>
                            {t("files.versions.changeFile")}
                        </Button>
                    </div>
                ) : (
                    <UploadForm
                        validator={validateFile}
                        onFileSelected={setFile}
                        hint={t("upload.hint")}
                        accept={PREVIEWABLE_EXTENSIONS}
                    />
                )}

                <label className={styles.field}>
                    {t("files.field.name")}
                    <input
                        type="text"
                        value={name}
                        onChange={(event) => setName(event.target.value)}
                        className={styles.control}
                        maxLength={MAX_TEXT_LENGTH}
                        pattern=".*\S.*"
                        title={t("files.field.nameRequired")}
                        required
                    />
                </label>

                <fieldset className={styles.version}>
                    <legend>{t("files.field.version")}</legend>
                    <div className={styles.versionInputs}>
                        <span>ver.</span>
                        <input
                            type="number"
                            aria-label={t("files.field.major")}
                            value={major}
                            onChange={(event) => setMajor(event.target.value)}
                            className={styles.control}
                            min="1"
                            max="999"
                            required
                        />
                        <span>.</span>
                        <input
                            type="number"
                            aria-label={t("files.field.minor")}
                            value={minor}
                            onChange={(event) => setMinor(event.target.value)}
                            className={styles.control}
                            min="0"
                            max="999"
                            required
                        />
                    </div>
                </fieldset>

                <label className={styles.field}>
                    {t("files.versions.changes")}
                    <textarea
                        rows="3"
                        value={comment}
                        onChange={(event) => setComment(event.target.value)}
                        className={styles.control}
                        maxLength={MAX_TEXT_LENGTH}
                        placeholder={t("files.versions.changesPlaceholder")}
                    />
                </label>
            </form>
        </Modal>
    );
}
