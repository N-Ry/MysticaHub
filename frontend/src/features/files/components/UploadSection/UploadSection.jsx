import { useState } from 'react';
import { uploadFile as apiUploadFile } from '../../../../api/fileApi.js';
import EditForm from "../EditForm/EditForm.jsx";
import UploadForm from "../../../../components/common/Form/UploadForm/UploadForm.jsx";
import styles from "./UploadSection.module.css";
import {useError} from "../../../../context/ErrorContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {getPreviewType, PREVIEWABLE_EXTENSIONS} from "../../../../utils/fileType.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {useI18n} from "../../../../i18n/index.js";

const MAX_FILE_SIZE = 20 * 1024 * 1024; // 20MB

/**
 * ファイルのアップロード。initialProject と initialTags は、設定の初期値。
 * onFileUpload には、入力した設定と、登録されたファイルを渡す
 */
export default function UploadSection({ onFileUpload, initialProject = null, initialTags = [] }) {
    const {t} = useI18n();
    const {showError} = useError();
    const [isUploading, setUploading] = useState(false);
    const [selectedFile, setSelectedFile] = useState(null);
    const getInitialMetadata = () => ({
        name: '', projectId: initialProject?.id ?? null, tags: initialTags, version: 1000, isPublic: true, comment: ''
    });
    const [fileMetadata, setFileMetadata] = useState(getInitialMetadata);

    const validateFile = (file) => {
        if (getPreviewType({name: file.name, mimeType: file.type}) === null) {
            showError(t("upload.typeNotAllowed"));
            return false;
        }
        if (file.size > MAX_FILE_SIZE) {
            showError(t("upload.tooLarge"));
            return false;
        }
        return true;
    };

    async function handleUpload() {
        if (!selectedFile) return;

        try {
            setUploading(true);

            const uploadedFile = await apiUploadFile(selectedFile, fileMetadata);

            if (onFileUpload) {
                onFileUpload(fileMetadata, uploadedFile);
            }

            handleCancel();

        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setUploading(false);
        }
    }

    const handleFileSelected = (file) => {
        setSelectedFile(file);
        setFileMetadata(prev => ({ ...prev, name: file.name }));
    };

    const handlePropertyChange = (key, value) => {
        setFileMetadata(prev => ({ ...prev, [key]: value }));
    };

    const handleCancel = () => {
        setSelectedFile(null);
        setFileMetadata(getInitialMetadata());
    };

    return (
        <Card>
            {!selectedFile ? (
                <UploadForm
                    validator={validateFile}
                    onFileSelected={handleFileSelected}
                    hint={t("upload.hint")}
                    accept={PREVIEWABLE_EXTENSIONS}
                />
            ) : (
                <EditForm
                    file={selectedFile}
                    value={fileMetadata}
                    initialProject={initialProject}
                    onPropertyChange={handlePropertyChange}
                >
                    <div className={styles.settingsActions}>
                        <Button variant="secondary" onClick={handleCancel} disabled={isUploading}>
                            {t("common.cancel")}
                        </Button>
                        <Button onClick={handleUpload} disabled={isUploading}>
                            {isUploading ? t("upload.uploading") : <><i className="bi bi-upload"></i> {t("upload.submit")}</>}
                        </Button>
                    </div>
                </EditForm>
            )}
        </Card>
    );
}
