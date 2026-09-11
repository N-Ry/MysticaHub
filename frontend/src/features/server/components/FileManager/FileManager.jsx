import {useState, useEffect, useRef} from 'react';
import Editor from '@monaco-editor/react';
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

export default function FileManager() {
    const {showError} = useError();
    const {showSuccess} = useSuccess();

    const [currentPath, setCurrentPath] = useState(['root']);
    const [files, setFiles] = useState([]);
    const [loading, setLoading] = useState(false);
    const [isUploading, setIsUploading] = useState(false);

    const [isEditorOpen, setIsEditorOpen] = useState(false);
    const [editingFile, setEditingFile] = useState(null);
    const [fileContent, setFileContent] = useState('');
    const [isSaving, setIsSaving] = useState(false);

    const [isDeleteModalOpen, setIsDeleteModalOpen] = useState(false);
    const [targetFileToDelete, setTargetFileToDelete] = useState(null);
    const [isDeleting, setIsDeleting] = useState(false);

    const fileInputRef = useRef(null);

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

    const handleFileChange = async (e) => {
        const file = e.target.files[0];
        if (!file) return;

        setIsUploading(true);
        try {
            const pathStr = getPathString(currentPath);
            await uploadFile(pathStr, file);
            showSuccess(`"${file.name}" をアップロードしました`);
            loadFiles(currentPath); // 一覧を再読み込み
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsUploading(false);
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
        setIsDeleteModalOpen(true);
    };

    const confirmDelete = async () => {
        if (!targetFileToDelete) return;
        setIsDeleting(true);
        try {
            await deleteFile(targetFileToDelete.path);
            showSuccess(`"${targetFileToDelete.name}" を削除しました`);
            setIsDeleteModalOpen(false);
            setTargetFileToDelete(null);
            loadFiles(currentPath);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsDeleting(false);
        }
    };

    const getLanguage = (fileName) => {
        if (!fileName) return 'plaintext';
        if (fileName.endsWith('.json')) return 'json';
        if (fileName.endsWith('.yml') || fileName.endsWith('.yaml')) return 'yaml';
        if (fileName.endsWith('.properties')) return 'ini';
        if (fileName.endsWith('.js')) return 'javascript';
        return 'plaintext';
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
                    <input
                        type="file"
                        ref={fileInputRef}
                        onChange={handleFileChange}
                        style={{ display: 'none' }}
                    />
                    <button
                        className={styles.toolBtn}
                        onClick={() => fileInputRef.current.click()}
                        disabled={isUploading}
                    >
                        <i className="bi bi-upload"></i>
                    </button>
                </div>
            </div>

            {/* file list */}
            <div className={styles.tableContainer}>
                <table className={styles.fileTable}>
                    <thead>
                        <tr>
                            <th className={styles.colName}>
                                Name
                            </th>
                            <th className={styles.colSize}>
                                Size
                            </th>
                            <th className={styles.colModified}>
                                Last Modified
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
                            <td colSpan="4" className={styles.loadingCell}>Loading...</td>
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
                                            title="Edit"
                                            onClick={(e) => { e.stopPropagation(); handleEditClick(file); }}
                                        >
                                            <i className="bi bi-pencil"></i>
                                        </button>
                                        <button
                                            className={styles.iconBtn}
                                            title="Download"
                                            onClick={(e) => handleDownload(e, file.name)}
                                        >
                                            <i className="bi bi-download"></i>
                                        </button>
                                        <button
                                            className={styles.deleteIconBtn}
                                            title="Delete"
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
            {isDeleteModalOpen && (
                <div className={styles.modalOverlay}>
                    <div className={styles.confirmModalContent}>
                        <div className={styles.modalHeader}>
                            <h4 className={styles.modalTitle}>
                                <i className="bi bi-exclamation-triangle-fill" style={{ color: '#dc3545' }}></i> ファイルの削除
                            </h4>
                            <button onClick={() => setIsDeleteModalOpen(false)} className={styles.closeBtn}>
                                <i className="bi bi-x-lg"></i>
                            </button>
                        </div>
                        <div className={styles.confirmBody}>
                            <p>本当に <strong>{targetFileToDelete?.name}</strong> を削除しますか？この操作は元に戻せません。</p>
                        </div>
                        <div className={styles.modalFooter}>
                            <button onClick={() => setIsDeleteModalOpen(false)} className={styles.cancelBtn}>Cancel</button>
                            <button onClick={confirmDelete} disabled={isDeleting} className={styles.deleteConfirmBtn}>
                                {isDeleting ? 'Deleting...' : 'Delete'}
                            </button>
                        </div>
                    </div>
                </div>
            )}

            {/* エディターモーダル */}
            {isEditorOpen && (
                <div className={styles.modalOverlay}>
                    <div className={styles.modalContent}>
                        <div className={styles.modalHeader}>
                            <h4 className={styles.modalTitle}>
                                <i className="bi bi-file-earmark-text"></i> {editingFile}
                            </h4>
                            <button onClick={() => setIsEditorOpen(false)} className={styles.closeBtn}>
                                <i className="bi bi-x-lg"></i>
                            </button>
                        </div>
                        <div className={styles.editorWrapper}>
                            <Editor
                                height="100%"
                                language={getLanguage(editingFile)}
                                theme="vs-dark"
                                value={fileContent}
                                onChange={(value) => setFileContent(value)}
                            />
                        </div>
                        <div className={styles.modalFooter}>
                            <button onClick={() => setIsEditorOpen(false)} className={styles.cancelBtn}>Cancel</button>
                            <button onClick={handleSaveFile} disabled={isSaving} className={styles.saveBtn}>
                                {isSaving ? 'Saving...' : 'Save changes'}
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </div>
    );
}
