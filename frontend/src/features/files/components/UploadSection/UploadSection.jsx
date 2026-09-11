import { useState } from 'react';
import { uploadFile as apiUploadFile } from '../../../../api/fileApi.js';
import EditForm from "../EditForm/EditForm.jsx";
import UploadForm from "../../../../components/common/Form/UploadForm/UploadForm.jsx";
import SubmitButton from "../../../../components/common/Buttons/PrimaryButton/PrimaryButton.jsx";
import WhiteButton from "../../../../components/common/Buttons/WhiteButton/WhiteButton.jsx";
import styles from "./UploadSection.module.css";
import {useError} from "../../../../context/ErrorContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";

const MAX_FILE_SIZE = 20 * 1024 * 1024; // 10MB
const ALLOWED_FILE_TYPES = [
    'image/jpeg', 'image/png', 'image/gif', 'image/webp',
    'application/pdf', 'model/gltf+json', 'model/gltf-binary'
];

export default function UploadSection({ onFileUpload }) {
    const {showError} = useError();
    const [isUploading, setUploading] = useState(false);
    const [selectedFile, setSelectedFile] = useState(null);
    const [fileMetadata, setFileMetadata] = useState({
        name: '', projectId: null, tags: [], version: 1000, isPublic: true, comment: ''
    });

    const is3DModel = (file) => {
        if (!file) return false;
        const fileName = file.name.toLowerCase();
        return fileName.endsWith('.gltf') || fileName.endsWith('.glb') ||
            file.type === 'model/gltf+json' || file.type === 'model/gltf-binary';
    };

    const validateFile = (file) => {
        if (!ALLOWED_FILE_TYPES.includes(file.type) && !is3DModel(file)) {
            showError('画像、PDF、または3Dモデル（GLTF/GLB）のみアップロード可能です。');
            return false;
        }
        if (file.size > MAX_FILE_SIZE) {
            showError('ファイルサイズは20MB以下にしてください。');
            return false;
        }
        return true;
    };

    async function handleUpload() {
        if (!selectedFile) return;
        try {
            setUploading(true);
            await apiUploadFile(selectedFile, fileMetadata);
            if (onFileUpload) onFileUpload(fileMetadata);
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
        setFileMetadata({
            name: '', projectId: null, tags: [], version: 1000, isPublic: true, comment: ''
        });
    };

    return (
        <div className={styles.uploadSection}>
            {!selectedFile ? (
                <UploadForm
                    validator={validateFile}
                    onFileSelected={handleFileSelected}
                    hint={"※ 画像、PDF、または GLTF/GLB (20MB以下)"}
                />
            ) : (
                <EditForm file={selectedFile} value={fileMetadata} onPropertyChange={handlePropertyChange}>
                    <div className={styles.settingsActions}>
                        <WhiteButton onClick={handleCancel} disabled={isUploading}>
                            キャンセル
                        </WhiteButton>
                        <SubmitButton type="button" onClick={handleUpload} disabled={isUploading}>
                            {isUploading ? 'アップロード中...' : <><i className="bi bi-upload"></i> この設定でアップロード</>}
                        </SubmitButton>
                    </div>
                </EditForm>
            )}
        </div>
    );
}
