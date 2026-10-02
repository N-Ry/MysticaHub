import { useState } from 'react';
import styles from "./Files.module.css";
import UploadSection from './components/UploadSection/UploadSection.jsx';
import FileList from './components/FileList/FileList.jsx';
import { SuccessModal } from "../../components/common/Modal/Modals.jsx";
import Title from "../../components/layouts/Title/Title.jsx";
import { Helmet } from "react-helmet-async";

export default function Files() {
    const [isSuccessModalVisible, setSuccessModalVisible] = useState(false);
    const [isUploadSectionVisible, setUploadSectionVisible] = useState(false);

    const [uploadedFileMetadata, setUploadedFileMetadata] = useState(null);
    const [refreshKey, setRefreshKey] = useState(0);

    // ファイルアップロード成功時に呼び出されるハンドラー
    const handleFileUploadSuccess = (metadata) => {
        setUploadedFileMetadata(metadata);
        setSuccessModalVisible(true);
        setRefreshKey(prev => prev + 1);
    };

    const handleCloseSuccessModal = () => {
        setSuccessModalVisible(false);
        setUploadedFileMetadata(null);
    };

    return (
        <div className={styles.container}>
            <Helmet>
                <title>Files | MysticaHub</title>
            </Helmet>

            <div className={styles.header}>
                <Title subtitle={"View and manage your files."}>
                    Files
                </Title>

                <button
                    type="button"
                    className={`${styles.uploadToggle} ${isUploadSectionVisible ? styles.uploadToggleActive : ""}`}
                    onClick={() => setUploadSectionVisible(!isUploadSectionVisible)}
                >
                    <span className={styles.uploadToggleIcon}>
                        <i className={`bi ${isUploadSectionVisible ? "bi-chevron-up" : "bi-cloud-arrow-up"}`}/>
                    </span>
                    <span className={styles.uploadToggleText}>
                        {isUploadSectionVisible ? "Close" : "Upload"}
                    </span>
                </button>
            </div>

            <div className={`${styles.uploadSectionWrapper} ${isUploadSectionVisible ? styles.uploadSectionVisible : ""}`}>
                <div className={styles.uploadSection}>
                    <UploadSection
                        onFileUpload={handleFileUploadSuccess}
                    />
                </div>
            </div>

            <FileList
                refreshKey={refreshKey}
            />

            <SuccessModal
                title={"アップロード完了"}
                isOpen={isSuccessModalVisible}
                onAction={handleCloseSuccessModal}
                actions={
                    <button
                        type="button"
                        className="btn btn-primary"
                        onClick={handleCloseSuccessModal}
                        style={{ width: '100%', marginTop: '16px' }}
                    >
                        確認して一覧へ戻る
                    </button>
                }
            >
                ファイル「
                <strong>
                    {uploadedFileMetadata?.name || '不明なファイル'}
                </strong>
                」を保存しました。
            </SuccessModal>
        </div>
    );
}
