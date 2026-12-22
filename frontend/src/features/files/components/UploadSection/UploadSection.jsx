import { useState } from 'react';
import { addFileVersion, getVersionCandidates, uploadFile as apiUploadFile } from '../../../../api/fileApi.js';
import EditForm from "../EditForm/EditForm.jsx";
import VersionCandidateModal from "../VersionCandidateModal/VersionCandidateModal.jsx";
import UploadForm from "../../../../components/common/Form/UploadForm/UploadForm.jsx";
import styles from "./UploadSection.module.css";
import {useError} from "../../../../context/ErrorContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {getUploadErrorKey, PREVIEWABLE_EXTENSIONS} from "../../../../utils/fileType.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {useI18n} from "../../../../i18n/index.js";

const MAX_VERSION = 999_999; // ver. 999.999

/**
 * ファイルのアップロード。initialProject と initialTags は、設定の初期値。
 * 既存のファイルの新しい版かもしれないときは、新しい版として保存するかを確かめる。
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
    const [candidates, setCandidates] = useState(null); // 新しい版かもしれない既存のファイル（確認中のみ）

    const validateFile = (file) => {
        const errorKey = getUploadErrorKey(file);
        if (errorKey) {
            showError(t(errorKey));
        }
        return errorKey === null;
    };

    async function handleUpload() {
        if (!selectedFile) return;

        setUploading(true);
        let found = [];
        try {
            found = await getVersionCandidates(fileMetadata.name, fileMetadata.projectId);
        } catch (error) {
            // 候補が分からなくても、新しいファイルとしては保存できる
            console.error(error);
        }

        if (found.length > 0) {
            setCandidates(found);
            setUploading(false);
            return;
        }
        await save(() => apiUploadFile(selectedFile, fileMetadata));
    }

    // 入力した番号が既存の版以下なら、既存の最新の版の次の番号にする
    const getNextVersion = (candidate) =>
        Math.min(Math.max(fileMetadata.version, (candidate.version ?? 0) + 1), MAX_VERSION);

    const handleCandidateChoice = (candidate) => save(() => candidate === null
        ? apiUploadFile(selectedFile, fileMetadata)
        : addFileVersion(candidate.id, selectedFile, {
            name: fileMetadata.name,
            version: getNextVersion(candidate),
            comment: fileMetadata.comment,
        }));

    async function save(send) {
        try {
            setUploading(true);

            const uploadedFile = await send();

            if (onFileUpload) {
                onFileUpload(fileMetadata, uploadedFile);
            }

            handleCancel();

        } catch (error) {
            showError(error.status === 409 ? t("files.versions.conflict") : getFriendlyErrorMessage(error));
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
        setCandidates(null);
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
            {candidates && (
                <VersionCandidateModal
                    name={fileMetadata.name}
                    candidates={candidates}
                    getNextVersion={getNextVersion}
                    isSaving={isUploading}
                    onChoose={handleCandidateChoice}
                    onCancel={() => setCandidates(null)}
                />
            )}
        </Card>
    );
}
