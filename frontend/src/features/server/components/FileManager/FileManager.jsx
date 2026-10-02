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
import {ConfirmationModal, ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import FileEditorModal from "../../../../components/common/Modal/FileEditor/FileEditor.jsx";
import {formatBytes} from "../../../../utils/fileManager.js";
import {useAuth} from "../../../../context/AuthContext.jsx";

const REQUIRED_FILES = ["level.dat"];
const REQUIRED_FOLDERS = ["region"];

export default function FileManager() {
    const {user} = useAuth();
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

    const [isConfirmModalOpen, setConfirmModalOpen] = useState(false);
    const [modalData, setModalData] = useState({
        folderName: '',
        exists: false,
        metaData: null,
        filesToUpload: [], // ユーザーがOKを押した後に送るファイル実体
        totalSize: '',
        fileCount: 0
    });
    const [commentInput, setCommentInput] = useState("");


    // コンポーネント内の先頭付近に追加
    const [visibility, setVisibility] = useState("private"); // 例: 公開設定
    const [environment, setEnvironment] = useState("development"); // 例: 環境設定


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
            showSuccess(editingFile + "の変更を保存しました。")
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
            showSuccess(`"${file.name}" をアップロードしました`);
            loadFiles(currentPath); // 一覧を再読み込み
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setUploading(false);
            e.target.value = '';
        }
    };

    const worldFileValidator = (fileArray) => {
        const topLevelFiles = new Set();
        const topLevelFolders = new Set();

        fileArray.forEach(file => {
            const pathParts = file.webkitRelativePath.split('/');

            if (pathParts.length === 2) {
                topLevelFiles.add(pathParts[1]);
            } else if (pathParts.length > 2) {
                topLevelFolders.add(pathParts[1]);
            }
        });

        // 必須ファイルがすべてあるかチェック
        if (REQUIRED_FILES.every(reqFile => topLevelFiles.has(reqFile))) {
            return true;
        }

        // 必須フォルダがすべてあるかチェック
        if (REQUIRED_FOLDERS.every(reqFolder => topLevelFolders.has(reqFolder))) {
            return true;
        }

        return false;
    }

    const handleWorldUpload = async (e) => {
        const files = e.target.files;

        if (!files || files.length === 0) {
            showError(
                "フォルダが指定されていない、または空のフォルダを指定しています。他のフォルダを指定してください。"
            )

            setConfirmModalOpen(false); // モーダルを非表示に
            e.target.value = ''; // 入力リセット
            return;
        }

        const fileArray = Array.from(files);

        const folderName = fileArray[0].webkitRelativePath.split('/')[0];
        const totalBytes = fileArray.reduce((sum, file) => sum + file.size, 0);
        const formattedSize = formatBytes(totalBytes);

        // ワールドデータとして適しているかチェック
        if (!worldFileValidator(fileArray)) {
            showError(
                "指定されたフォルダはMinecraftワールドデータでないか、欠損したワールドデータです。他のフォルダを指定してください。"
            )

            setConfirmModalOpen(false); // モーダルを非表示に
            e.target.value = ''; // 入力リセット
            return;
        }

        setModalData({
            folderName,
            exists: true,
            metaData: null,
            filesToUpload: fileArray,
            totalSize: formattedSize,
            fileCount: fileArray.length
        });

        setCommentInput("");
        setConfirmModalOpen(true)

        e.target.value = '';
    }

    const handleCancelWorldUpload = () => {
        setConfirmModalOpen(false);
        setModalData(
            {
                folderName: '',
                exists: false,
                metaData: null,
                filesToUpload: []
            });
    };

    const handleConfirmWorldUpload = async () => {
        setConfirmModalOpen(false);
        setUploading(true);

        try {
            console.log("アップロード開始!", {
                comment: commentInput,
                filesCount: modalData.filesToUpload.length
            });
            // await uploadFolder(modalData.filesToUpload, commentInput);
            alert("アップロードが完了しました（仮）");
        } catch (error) {
            alert(`エラー: ${error.message}`);
        } finally {
            setUploading(false);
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
            showSuccess(`"${targetFileToDelete.name}" を削除しました`);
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
                    <label
                        className={`${styles.toolBtn} ${isUploading ? styles.disabled : ''}`}
                        style={{ cursor: isUploading ? 'not-allowed' : 'pointer' }}
                    >
                        <input
                            type="file"
                            webkitdirectory="true"
                            directory="true"
                            multiple
                            onChange={handleWorldUpload}
                            disabled={isUploading}
                            style={{ display: 'none' }}
                        />
                        <i className="bi bi-globe-asia-australia-fill"></i>
                    </label>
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
            <ExclamationModal
                isOpen={isDeleteModalOpen}
                title="ファイルの削除"
                onCancel={() => setDeleteModalOpen(false)}
                onConfirm={confirmDelete}
                confirmButtonText={isDeleting ? 'Deleting...' : 'Delete'}
                isEnabledConfirmButton={!isDeleting}
            >
                <p>本当に <strong>{targetFileToDelete?.name}</strong> を削除しますか？この操作は元に戻せません。</p>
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

            {/* Prototype上書き確認モーダル */}
            <ConfirmationModal
                title="ワールドデータのアップロード確認"
                isOpen={isConfirmModalOpen}
                onCancel={handleCancelWorldUpload}
                onConfirm={handleConfirmWorldUpload}
                confirmButtonText={modalData.exists ? '上書きしてアップロード' : 'アップロード実行'}
            >
                <div className={styles.uploadConfirmWrapper}>
                    <label className={styles.uploadFileLabel}>
                        Share these documents:
                    </label>

                    <div className={styles.uploadFileInfoGroup}>
                        <div className={styles.uploadFileInfoIcon}>
                            <i className="bi bi-globe"></i>
                        </div>

                        <div className={styles.uploadFileInfoText}>
                            <div className={styles.uploadFileInfoTitle}>
                                {modalData.folderName}
                            </div>
                            <div className={styles.uploadFileInfoSubtitle}>
                                {modalData.totalSize} • {modalData.fileCount} files
                            </div>

                            <label className={styles.uploadFileChangeBtn}>
                                フォルダを変更
                                <input
                                    type="file"
                                    webkitdirectory="true"
                                    directory="true"
                                    multiple
                                    style={{ display: 'none' }}
                                    onChange={handleWorldUpload}
                                />
                            </label>
                        </div>

                        <div className={styles.uploadFileList}>
                            <ul>
                                {modalData.filesToUpload.map((file, idx) => (
                                    <li key={idx}>{file.webkitRelativePath}</li>
                                ))}
                            </ul>
                        </div>
                    </div>


                    <div className={styles.uploadSettingsGroup}>

                        {/* 設定項目2 */}
                        <div className={styles.uploadSettingItem}>
                            <label className={styles.uploadFileLabel}>
                                Envorionment:
                            </label>
                            <select
                                className={styles.uploadSelect}
                                value={environment}
                                onChange={(e) => setEnvironment(e.target.value)}
                            >
                                <option value="development">開発環境 (Dev)</option>
                                <option value="staging">ステージング (Staging)</option>
                                <option value="production">[非推奨] 本番環境 (Prod)</option>
                            </select>

                            {environment === "production" && (
                                <div className={styles.uploadSettingWarning}>
                                    <i className="bi bi-exclamation-triangle" style={{ marginRight: '6px' }}></i>
                                    <div>
                                        <strong>警告:</strong> 本番環境へのアップロードは、現在稼働中のワールドに破壊的な変更をもたらす可能性があります。
                                    </div>
                                </div>
                            )}
                        </div>
                    </div>

                    <div className={styles.uploadFileInputGroup}>
                        <label className={styles.uploadFileLabel}>
                            Comment (Optional):
                        </label>

                        <textarea
                            className={styles.uploadFileInputTextarea}
                            rows="3"
                            placeholder="変更点やバージョン情報を入力してください..."
                            value={commentInput}
                            onChange={(e) => setCommentInput(e.target.value)}
                        />
                    </div>
                </div>
            </ConfirmationModal>
        </div>
    );
}
