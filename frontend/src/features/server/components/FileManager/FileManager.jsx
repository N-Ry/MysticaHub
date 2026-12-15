import {useState, useEffect} from 'react';
import styles from './FileManager.module.css';
import { useError } from "../../../../context/ErrorContext.jsx"
import {
    fetchFiles,
    fetchFileContent,
    saveFileContent,
    getDownloadUrl,
    uploadFile,
    deleteFile
} from '../../../../api/serverApi';
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import FileEditorModal from "../../../../components/common/Modal/FileEditor/FileEditor.jsx";
import {useI18n} from "../../../../i18n/index.js";

export default function FileManager() {
    const {t, tRich} = useI18n();
    const {showError} = useError();
    const {showSuccess} = useSuccess();

    const [currentPath, setCurrentPath] = useState(['root']);
    const [files, setFiles] = useState([]);
    const [loading, setLoading] = useState(false);
    const [isUploading, setUploading] = useState(false);

    const [isEditorOpen, setIsEditorOpen] = useState(false);
    const [editingFile, setEditingFile] = useState(null);
    const [fileContent, setFileContent] = useState('');
    const [isSaving, setIsSaving] = useState(false);

    const [isDeleteModalOpen, setDeleteModalOpen] = useState(false);
    const [targetFileToDelete, setTargetFileToDelete] = useState(null);
    const [isDeleting, setIsDeleting] = useState(false);

    const getPathString = (pathArray) => {
        return pathArray.slice(1).join('/');
    };

    const loadFiles = async (pathArray) => {
        setLoading(true);
        try {
            const pathStr = getPathString(pathArray);
            const data = await fetchFiles(pathStr);
            setFiles(data);
            setCurrentPath(pathArray);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setLoading(false);
        }
    };

    const handleFolderClick = (folderName) => {
        const newPath = [...currentPath, folderName];
        loadFiles(newPath);
    };

    const handleGoUp = () => {
        if (currentPath.length <= 1) return;
        const newPath = [...currentPath];
        newPath.pop();
        loadFiles(newPath);
    };

    const handleReload = () => {
        loadFiles(currentPath);
    }

    const handleEditClick = async (file) => {
        const fullPathArray = [...currentPath, file.name];
        const filePathStr = getPathString(fullPathArray);
        try {
            const content = await fetchFileContent(filePathStr);
            setEditingFile(filePathStr);
            setFileContent(content);
            setIsEditorOpen(true);
        } catch (error) {
            showError(getFriendlyErrorMessage(error))
        }
    };

    const handleSaveFile = async () => {
        setIsSaving(true);
        try {
            await saveFileContent(editingFile, fileContent);
            showSuccess(t("fileManager.saved", {name: editingFile}))
            setIsEditorOpen(false);
        } catch (error) {
            showError(getFriendlyErrorMessage(error))
        } finally {
            setIsSaving(false);
        }
    };

    const handleDownload = (e, fileName) => {
        e.stopPropagation();
        const fullPathArray = [...currentPath, fileName];
        window.open(getDownloadUrl(getPathString(fullPathArray)), '_blank');
    };

    const handleFileUpload = async (e) => {
        const file = e.target.files[0];
        if (!file) return;

        setUploading(true);
        try {
            const pathStr = getPathString(currentPath);
            await uploadFile(pathStr, file);
            showSuccess(t("fileManager.uploaded", {name: file.name}));
            loadFiles(currentPath); // 一覧を再読み込み
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setUploading(false);
            e.target.value = '';
        }
    };

    const handleDeleteClick = (e, file) => {
        e.stopPropagation();
        const fullPathArray = [...currentPath, file.name];
        setTargetFileToDelete({
            name: file.name,
            path: getPathString(fullPathArray)
        });
        setDeleteModalOpen(true);
    };

    const confirmDelete = async () => {
        if (!targetFileToDelete) return;
        setIsDeleting(true);
        try {
            await deleteFile(targetFileToDelete.path);
            showSuccess(t("files.deleted", {name: targetFileToDelete.name}));
            setDeleteModalOpen(false);
            setTargetFileToDelete(null);
            loadFiles(currentPath);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsDeleting(false);
        }
    };

    useEffect(() => {
        loadFiles(['root']);
    }, []);

    return (
        <div className={styles.fileManagerContainer}>
            {/* toolbar */}
            <div className={styles.toolbar}>
                <span className={styles.breadcrumb}>
                    <i className="bi bi-hdd-fill"></i>{' '}
                    {currentPath.map((folder, index) => (
                        <span key={index} className={styles.pathItemWrapper}>
                            <span onClick={() => loadFiles(currentPath.slice(0, index + 1))} className={styles.pathItem}>
                                {folder}
                            </span>
                            {index < currentPath.length - 1 && <span className={styles.separator}>/</span>}
                        </span>
                    ))}
                </span>
                <div className={styles.actions}>
                    <button className={styles.toolBtn}>
                        <i className="bi bi-folder-plus"></i>
                    </button>
                    <label
                        className={`${styles.toolBtn} ${isUploading ? styles.disabled : ''}`}
                        style={{ cursor: isUploading ? 'not-allowed' : 'pointer' }}
                    >
                        <input
                            type="file"
                            onChange={handleFileUpload}
                            disabled={isUploading}
                            style={{ display: 'none' }}
                        />
                        <i className="bi bi-upload"></i>
                    </label>
                    <button
                        className={styles.toolBtn}
                        onClick={handleReload}
                    >
                        <i className="bi bi-arrow-clockwise"></i>
                    </button>
                </div>
            </div>

            {/* file list */}
            <div className={styles.tableContainer}>
                <table className={styles.fileTable}>
                    <thead>
                        <tr>
                            <th className={styles.colName}>
                                {t("fileManager.name")}
                            </th>
                            <th className={styles.colSize}>
                                {t("fileManager.size")}
                            </th>
                            <th className={styles.colModified}>
                                {t("fileManager.modified")}
                            </th>
                            <th className={styles.colActions}></th>
                        </tr>
                    </thead>
                    <tbody>
                    {currentPath.length > 1 && (
                        <tr className={styles.fileRow} onClick={handleGoUp}>
                            <td colSpan="4">
                                <div className={styles.nameCell}>
                                    <i className={`bi bi-arrow-90deg-up ${styles.upIcon}`}></i>
                                    <span className={styles.fileName}>..</span>
                                </div>
                            </td>
                        </tr>
                    )}

                    {loading && (
                        <tr>
                            <td colSpan="4" className={styles.loadingCell}>{t("common.loading")}</td>
                        </tr>
                    )}

                    {!loading && files.map((file, idx) => (
                        <tr
                            key={idx}
                            className={styles.fileRow}
                            onClick={() => file.isDirectory ? handleFolderClick(file.name) : handleEditClick(file)}
                        >
                            <td className={styles.colName}>
                                <div className={styles.nameCell}>
                                    {file.isDirectory ? (
                                        <i className={`bi bi-folder-fill ${styles.folderIcon}`}></i>
                                    ) : (
                                        <i className={`bi bi-file-earmark-text ${styles.fileIcon}`}></i>
                                    )}
                                    <span className={styles.fileName}>{file.name}</span>
                                </div>
                            </td>
                            <td className={styles.colSize}>
                                {file.isDirectory ? '-' : `${(file.size / 1024).toFixed(1)} KB`}
                            </td>
                            <td className={styles.colModified}>
                                {file.lastModified}
                            </td>
                            <td className={styles.colActions}>
                                {!file.isDirectory && (
                                    <div className={styles.actionButtons}>
                                        <button
                                            className={styles.iconBtn}
                                            title={t("common.edit")}
                                            onClick={(e) => { e.stopPropagation(); handleEditClick(file); }}
                                        >
                                            <i className="bi bi-pencil"></i>
                                        </button>
                                        <button
                                            className={styles.iconBtn}
                                            title={t("common.download")}
                                            onClick={(e) => handleDownload(e, file.name)}
                                        >
                                            <i className="bi bi-download"></i>
                                        </button>
                                        <button
                                            className={styles.deleteIconBtn}
                                            title={t("common.delete")}
                                            onClick={(e) => handleDeleteClick(e, file)}
                                        >
                                            <i className="bi bi-trash"></i>
                                        </button>
                                    </div>
                                )}
                            </td>
                        </tr>
                    ))}
                    </tbody>
                </table>
            </div>

            {/* 削除確認モーダル */}
            <ExclamationModal
                isOpen={isDeleteModalOpen}
                title={t("files.deleteTitle")}
                onCancel={() => setDeleteModalOpen(false)}
                onConfirm={confirmDelete}
                confirmButtonText={isDeleting ? t("common.deleting") : t("common.delete")}
                confirmDisabled={isDeleting}
            >
                <p>
                    {tRich("fileManager.deleteConfirm", {
                        name: <strong key="name">{targetFileToDelete?.name}</strong>,
                    })}
                    {" "}{t("common.irreversible")}
                </p>
            </ExclamationModal>

            {/* エディターモーダル */}
            <FileEditorModal
                title={editingFile}
                isOpen={isEditorOpen}
                file={editingFile}
                onCancel={() => setIsEditorOpen(false)}
                onChange={(value) => setFileContent(value)}
                onSave={handleSaveFile}
                isSaving={isSaving}
                value={fileContent}
            />
        </div>
    );
}
