import {useEffect, useState} from "react";
import {Link, Navigate, useLocation, useNavigate, useParams} from "react-router-dom";
import {downloadFile, getFile, getFileVersions, updateFile} from "../../../../api/fileApi.js";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import Page from "../../../../components/layouts/Page/Page.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {formatBytes, formatVersion, saveBlob} from "../../../../utils/fileManager.js";
import FileEditForm from "../../components/FileEditForm/FileEditForm.jsx";
import FilePreview from "../../components/FilePreview/FilePreview.jsx";
import VersionUploadModal from "../../components/VersionUploadModal/VersionUploadModal.jsx";
import styles from "./FileDetail.module.css";
import {useI18n} from "../../../../i18n/index.js";

export default function FileDetail() {
    const {id} = useParams();

    // 未実装の /files/favorite などは、これまで通りダッシュボードへ
    if (!/^\d+$/.test(id)) {
        return <Navigate to="/dashboard" replace/>;
    }

    // key で別ファイルへの遷移時に状態をリセットする
    return <FileDetailContent key={id} id={id}/>;
}

function FileDetailContent({id}) {
    const {t} = useI18n();
    const navigate = useNavigate();
    const location = useLocation();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [file, setFile] = useState(null);
    const [errorMessage, setErrorMessage] = useState(null);
    const [isDownloading, setIsDownloading] = useState(false);
    const [isSaving, setIsSaving] = useState(false);
    const [versions, setVersions] = useState(null);
    const [versionsError, setVersionsError] = useState(null);
    const [isAddingVersion, setIsAddingVersion] = useState(false);

    // 一覧の「編集」から直接編集モードで開けるよう、履歴の state で管理する
    const isEditing = Boolean(location.state?.edit && file?.editable);

    const setEditing = (edit) => {
        navigate(`/files/${id}`, {replace: true, state: edit ? {edit: true} : null});
    };

    useEffect(() => {
        const controller = new AbortController();

        getFile(id, controller.signal)
            .then(setFile)
            .catch((error) => {
                if (!controller.signal.aborted) {
                    setErrorMessage(getFriendlyErrorMessage(error));
                }
            });

        // 履歴が読めなくても、ファイル自体は表示する
        getFileVersions(id, controller.signal)
            .then(setVersions)
            .catch((error) => {
                if (!controller.signal.aborted) {
                    setVersionsError(getFriendlyErrorMessage(error));
                }
            });

        return () => controller.abort();
    }, [id]);

    const handleVersionUploaded = (uploaded) => {
        setIsAddingVersion(false);
        showSuccess(t("files.versions.posted", {version: formatVersion(uploaded.version)}));
        navigate(`/files/${uploaded.id}`);
    };

    const handleSave = async (values) => {
        try {
            setIsSaving(true);
            setFile(await updateFile(id, values));
            setEditing(false);
            showSuccess(t("files.updated"));
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsSaving(false);
        }
    };

    const handleDownload = async () => {
        try {
            setIsDownloading(true);
            saveBlob(await downloadFile(id), file.name);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsDownloading(false);
        }
    };

    return (
        <Page
            title={file?.name ?? t("files.detailTitle")}
            heading={<span className={styles.heading}>{file?.name ?? t("files.detailTitle")}</span>}
            subtitle={getSubtitle(file, isEditing, t)}
            actions={!isEditing && (
                <>
                    <Button variant="secondary" onClick={() => navigate("/files")}>
                        <i className="bi bi-arrow-left"></i> {t("files.backToList")}
                    </Button>
                    {versions?.canAddVersion && (
                        <Button variant="secondary" onClick={() => setIsAddingVersion(true)}>
                            <i className="bi bi-file-earmark-arrow-up"></i> {t("files.versions.add")}
                        </Button>
                    )}
                    {file?.editable && (
                        <Button variant="secondary" onClick={() => setEditing(true)}>
                            <i className="bi bi-pencil"></i> {t("common.edit")}
                        </Button>
                    )}
                    <Button onClick={handleDownload} disabled={!file || isDownloading}>
                        <i className="bi bi-download"></i>
                        {isDownloading ? t("common.downloading") : t("common.download")}
                    </Button>
                </>
            )}
        >
            {file ? (
                <div className={styles.layout}>
                    <Card title={t("files.preview")} mutedHeader className={styles.preview}>
                        <FilePreview file={file}/>
                    </Card>
                    <Card title={isEditing ? t("files.editInformation") : t("files.information")} mutedHeader bodyClassName={styles.information}>
                        {isEditing ? (
                            <FileEditForm
                                file={file}
                                isSaving={isSaving}
                                onSave={handleSave}
                                onCancel={() => setEditing(false)}
                            />
                        ) : (
                            <FileProperties file={file}/>
                        )}
                    </Card>
                    <Card title={t("files.versions.history")} mutedHeader className={styles.history}>
                        <VersionHistory currentId={file.id} versions={versions?.versions} errorMessage={versionsError}/>
                    </Card>
                    {isAddingVersion && versions && (
                        <VersionUploadModal
                            latest={versions.versions[0]}
                            onClose={() => setIsAddingVersion(false)}
                            onUploaded={handleVersionUploaded}
                        />
                    )}
                </div>
            ) : (
                <Card>
                    <p className={styles.message} role={errorMessage ? "alert" : "status"}>
                        {errorMessage ?? t("common.loading")}
                    </p>
                </Card>
            )}
        </Page>
    );
}

function getSubtitle(file, isEditing, t) {
    if (!file) return null;
    if (isEditing) return t("files.editHint");

    return `${file.mimeType || t("files.unknownFormat")} · ${formatBytes(file.size)}`;
}

function FileProperties({file}) {
    const {t, locale} = useI18n();

    return (
        <div className={styles.properties}>
            <dl className={styles.group}>
                <Property label={t("files.field.version")}>
                    {file.version == null ? t("common.notSet") : formatVersion(file.version)}
                </Property>
                <Property label={t("files.field.visibility")}>
                    {file.isPublic ? <Badge>{t("files.field.public")}</Badge> : <Badge variant="neutral">{t("files.field.private")}</Badge>}
                </Property>
                <Property label={t("files.field.project")}>{file.projectName || t("common.notSet")}</Property>
                <Property label={t("files.field.tags")}>
                    {file.tags?.length > 0
                        ? <div className={styles.tags}>{file.tags.map((tag) => <Badge key={tag}>{tag}</Badge>)}</div>
                        : t("common.none")}
                </Property>
            </dl>

            <dl className={styles.group}>
                <Property label={t("files.field.type")}>{file.mimeType || t("common.unknown")}</Property>
                <Property label={t("files.field.size")}>{formatBytes(file.size)}</Property>
                <Property label={t("files.field.uploadedAt")}>
                    {file.uploadedAt ? new Date(file.uploadedAt).toLocaleString(locale) : t("common.unknown")}
                </Property>
                <Property label={t("files.field.uploadedBy")}><UserInfo user={file.user}/></Property>
            </dl>

            <dl className={styles.group}>
                <Property label={t("files.field.comment")} stacked>{file.comment || t("common.none")}</Property>
            </dl>
        </div>
    );
}

/** 同じファイルの版の一覧。表示中の版はリンクにしない */
function VersionHistory({currentId, versions, errorMessage}) {
    const {t, locale} = useI18n();

    if (!versions) {
        return (
            <p className={styles.historyMessage} role={errorMessage ? "alert" : "status"}>
                {errorMessage ?? t("common.loading")}
            </p>
        );
    }

    return (
        <ol className={styles.historyList}>
            {versions.map((version, index) => (
                <li key={version.id} className={styles.historyItem}>
                    <div className={styles.historyHeader}>
                        <span className={styles.historyVersion}>
                            {version.version == null ? t("common.notSet") : formatVersion(version.version)}
                        </span>
                        {index === 0 && <Badge>{t("files.versions.latest")}</Badge>}
                        {version.id === currentId
                            ? <Badge variant="neutral">{t("files.versions.current")}</Badge>
                            : <Link to={`/files/${version.id}`} className={styles.historyName}>{version.name}</Link>}
                    </div>
                    <div className={styles.historyMeta}>
                        {version.user?.displayName ?? t("common.unknown")}
                        {" · "}
                        {version.uploadedAt ? new Date(version.uploadedAt).toLocaleString(locale) : t("common.unknown")}
                    </div>
                    {version.comment && <p className={styles.historyComment}>{version.comment}</p>}
                </li>
            ))}
        </ol>
    );
}

/** ラベルと値の1行。stacked=true で値をラベルの下に置く（長文用） */
function Property({label, stacked = false, children}) {
    return (
        <div className={`${styles.property} ${stacked ? styles.stacked : ""}`}>
            <dt>{label}</dt>
            <dd>{children}</dd>
        </div>
    );
}
