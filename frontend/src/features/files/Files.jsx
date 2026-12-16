import {useState} from "react";
import {useSearchParams} from "react-router-dom";
import Page from "../../components/layouts/Page/Page.jsx";
import {Button} from "../../components/common/Buttons/Buttons.jsx";
import {SuccessModal} from "../../components/common/Modal/Modals.jsx";
import UploadSection from "./components/UploadSection/UploadSection.jsx";
import FileList from "./components/FileList/FileList.jsx";
import styles from "./Files.module.css";
import {useI18n} from "../../i18n/index.js";

export default function Files() {
    const {t, tRich} = useI18n();
    const [searchParams, setSearchParams] = useSearchParams();
    const uploader = searchParams.get("uploader") ?? "";
    const projectId = /^\d+$/.test(searchParams.get("project")) ? searchParams.get("project") : "";
    const [isUploadSectionVisible, setUploadSectionVisible] = useState(false);
    const [uploadedFileMetadata, setUploadedFileMetadata] = useState(null);
    const [refreshKey, setRefreshKey] = useState(0);

    // ファイルアップロード成功時に呼び出されるハンドラー
    const handleFileUploadSuccess = (metadata) => {
        setUploadedFileMetadata(metadata);
        setRefreshKey((prev) => prev + 1);
    };

    const handleCloseSuccessModal = () => {
        setUploadedFileMetadata(null);
    };

    // changes: {uploader, project}。空文字にすると絞り込みを外す
    const handleUrlFiltersChange = (changes) => setSearchParams((current) => {
        const next = new URLSearchParams(current);
        Object.entries(changes).forEach(([name, value]) => value ? next.set(name, value) : next.delete(name));
        return next;
    });

    return (
        <Page
            title={t("files.title")}
            subtitle={t("files.subtitle")}
            actions={
                <Button
                    className={styles.uploadToggle}
                    aria-expanded={isUploadSectionVisible}
                    onClick={() => setUploadSectionVisible((prev) => !prev)}
                >
                    <i className={`bi ${isUploadSectionVisible ? "bi-chevron-up" : "bi-cloud-arrow-up"}`}></i>
                    {isUploadSectionVisible ? t("common.close") : t("common.upload")}
                </Button>
            }
        >
            <div
                className={`${styles.uploadWrapper} ${isUploadSectionVisible ? styles.uploadVisible : ""}`}
                inert={!isUploadSectionVisible}
            >
                <div className={styles.uploadInner}>
                    <UploadSection onFileUpload={handleFileUploadSuccess}/>
                </div>
            </div>

            <FileList
                refreshKey={refreshKey}
                uploader={uploader}
                projectId={projectId}
                onUrlFiltersChange={handleUrlFiltersChange}
            />

            <SuccessModal
                title={t("files.uploadedTitle")}
                isOpen={uploadedFileMetadata !== null}
                onAction={handleCloseSuccessModal}
                actionButtonText={t("files.uploadedAction")}
            >
                {tRich("files.uploadedMessage", {
                    name: <strong key="name">{uploadedFileMetadata?.name || t("files.unknownFile")}</strong>,
                })}
            </SuccessModal>
        </Page>
    );
}
