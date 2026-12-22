import { Fragment, useState, useEffect } from 'react';
import { Link, useNavigate } from "react-router-dom";
import { deleteFile, downloadFile, getFiles, getFileVersions } from '../../../../api/fileApi.js';
import {getProjects} from "../../../../api/projectApi.js";
import TagFilter from "../TagFilter/TagFilter.jsx";
import UploaderFilter from "../UploaderFilter/UploaderFilter.jsx";
import PagingTable from "../../../../components/common/Table/PagingTable/PagingTable.jsx";
import FileInfo from "../../../../components/common/File/FileInfo/FileInfo.jsx";
import { Dropdown } from "react-bootstrap";
import ItemDropdownMenu from "../../../../components/common/Table/ItemDropdownMenu/ItemDropdownMenu.jsx";
import FilterBar, {FilterField} from "../../../../components/common/Form/FilterBar/FilterBar.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import styles from "./FileList.module.css";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {formatVersion, saveBlob} from "../../../../utils/fileManager.js";
import {useI18n} from "../../../../i18n/index.js";

const PAGE_SIZE = 10;
const NO_CONDITIONS = {page: 1, keyword: "", tags: [], sortBy: "id", sortDirection: "ASC"};

const COLUMNS = [
    {key: "name", labelKey: "files.column.file", className: styles.colFile},
    {key: "project.name", labelKey: "files.column.project"},
    {key: "tags", labelKey: "files.column.tags", className: styles.colTags},
    {key: "version", labelKey: "files.column.version"},
    {key: "uploadedAt", labelKey: "files.column.uploadedAt", className: styles.colDate},
    {key: "userId", labelKey: "files.column.user", className: styles.colUser},
];

export default function FileList({ refreshKey, uploader, projectId, onUrlFiltersChange }) {
    const {t, tRich, locale} = useI18n();
    const navigate = useNavigate();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [query, setQuery] = useState(NO_CONDITIONS); // 条件を変えたら page を 1 に戻す
    const urlFilters = `${projectId}/${uploader}`;
    const [listedUrlFilters, setListedUrlFilters] = useState(urlFilters);
    const [projects, setProjects] = useState([]);
    const [reloadKey, setReloadKey] = useState(0);
    const [files, setFiles] = useState([]);
    const [totalPages, setTotalPages] = useState(0);
    const [totalFiles, setTotalFiles] = useState(0);
    const [isLoadingList, setIsLoadingList] = useState(true);
    const [deleteTarget, setDeleteTarget] = useState(null);
    const [isDeleting, setIsDeleting] = useState(false);
    const [downloadingId, setDownloadingId] = useState(null);
    // 過去の版を開いている行。ファイルの ID ごとに、読み込んだ過去の版（読み込み中は null）
    const [pastVersions, setPastVersions] = useState({});

    // 投稿者とプロジェクトは URL で決まり、ブラウザーの「戻る」でも変わるため、ここで最初のページに戻す
    if (urlFilters !== listedUrlFilters) {
        setListedUrlFilters(urlFilters);
        setQuery((current) => ({...current, page: 1}));
    }

    useEffect(() => {
        // 条件を続けて変えたとき、古い応答で上書きしないようにする
        let ignore = false;

        async function load() {
            setIsLoadingList(true);
            try {
                const {page, keyword, tags, sortBy, sortDirection} = query;
                // 同じファイルの版は、最新の版の 1 行にまとめる
                const data = await getFiles(page, PAGE_SIZE, keyword, {tags, version: "LATEST", uploader, projectId}, sortBy, sortDirection);
                if (ignore) return;

                setFiles(data.content || []);
                setPastVersions({});
                setTotalPages(data.totalPages || 0);
                setTotalFiles(data.totalElements || 0);
            } catch (error) {
                if (!ignore) showError(getFriendlyErrorMessage(error));
            } finally {
                if (!ignore) setIsLoadingList(false);
            }
        }

        load();

        return () => {
            ignore = true;
        };
    }, [query, uploader, projectId, refreshKey, reloadKey, showError]);

    useEffect(() => {
        let ignore = false;

        getProjects()
            .then((data) => !ignore && setProjects(data))
            .catch((error) => !ignore && showError(getFriendlyErrorMessage(error)));

        return () => {
            ignore = true;
        };
    }, [showError]);

    const changeQuery = (changes) => setQuery((current) => ({...current, page: 1, ...changes}));

    // ファイル名のリンクやメニューの操作は、それぞれの動作に任せる
    const handleRowClick = (event, fileId) => {
        if (event.target.closest("a, button, [data-row-ignore]")) return;

        navigate(`/files/${fileId}`);
    };

    const handleDownload = async (file) => {
        try {
            setDownloadingId(file.id);
            saveBlob(await downloadFile(file.id), file.name);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setDownloadingId(null);
        }
    };

    const togglePastVersions = async (file) => {
        if (file.id in pastVersions) {
            setPastVersions((current) => withoutKey(current, file.id));
            return;
        }

        setPastVersions((current) => ({...current, [file.id]: null}));
        try {
            const {versions} = await getFileVersions(file.id);
            // 版の一覧は新しい順のため、この行より後ろが過去の版
            const past = versions.slice(versions.findIndex(({id}) => id === file.id) + 1);
            setPastVersions((current) => file.id in current ? {...current, [file.id]: past} : current);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
            setPastVersions((current) => withoutKey(current, file.id));
        }
    };

    const handleDeleteCancel = () => {
        // 削除の実行中は閉じない
        if (!isDeleting) setDeleteTarget(null);
    };

    const handleDeleteConfirm = async () => {
        try {
            setIsDeleting(true);
            await deleteFile(deleteTarget.id);
            showSuccess(t("files.deleted", {name: deleteTarget.name}));

            // ページ内の最後の1件を消した場合は、空のページを表示しないよう前のページへ
            if (files.length === 1 && query.page > 1) changeQuery({page: query.page - 1});
            else setReloadKey((key) => key + 1);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsDeleting(false);
            setDeleteTarget(null);
        }
    };

    const handleSort = (columnKey) => {
        const isReversed = query.sortBy === columnKey && query.sortDirection === "ASC";
        changeQuery({sortBy: columnKey, sortDirection: isReversed ? "DESC" : "ASC"});
    };

    const renderSortIcon = (columnKey) => {
        if (query.sortBy !== columnKey) {
            return null;
        }

        return <i className={`bi ${query.sortDirection === 'ASC' ? "bi-chevron-up" : "bi-chevron-down"} ms-1`}></i>;
    };

    const isFiltered = query.tags.length > 0 || uploader !== "" || projectId !== "";
    const projectName = projects.find(({id}) => String(id) === projectId)?.name;

    return (
        <div className={styles.table}>
            <FilterBar
                placeholder={t("files.search")}
                onSearch={(keyword) => changeQuery({keyword})}
                filters={{uploader, projectId, tags: query.tags}}
                onApply={({uploader: username, projectId: project, ...changes}) => {
                    changeQuery(changes);
                    if (username !== uploader || project !== projectId) onUrlFiltersChange({uploader: username, project});
                }}
                renderFilters={(draft, change) => (
                    <>
                        <UploaderFilter value={draft.uploader} onChange={(username) => change({uploader: username})}/>
                        <FilterField
                            label={t("files.field.project")}
                            allLabel={t("projects.allProjects")}
                            value={draft.projectId}
                            onChange={(project) => change({projectId: project})}
                            options={projects.map(({id, name}) => ({value: String(id), label: name}))}
                        />
                        <TagFilter value={draft.tags} onChange={(tags) => change({tags})}/>
                    </>
                )}
                isFiltered={isFiltered}
                onClear={() => {
                    changeQuery({keyword: "", tags: []});
                    if (uploader || projectId) onUrlFiltersChange({uploader: "", project: ""});
                }}
                count={t("common.fileCount", {count: totalFiles})}
            >
                {uploader && (
                    <span className={styles.uploader}>
                        {t("files.uploaderFilter", {name: uploader})}
                        <button type="button" aria-label={t("files.clearUploader")} onClick={() => onUrlFiltersChange({uploader: ""})}>
                            <i className="bi bi-x-lg"></i>
                        </button>
                    </span>
                )}
                {projectName && (
                    <span className={styles.uploader}>
                        <span className={styles.filterName}>{t("files.projectFilter", {name: projectName})}</span>
                        <button
                            type="button"
                            aria-label={t("files.clearProject")}
                            onClick={() => onUrlFiltersChange({project: ""})}
                        >
                            <i className="bi bi-x-lg"></i>
                        </button>
                    </span>
                )}
            </FilterBar>

            <PagingTable
                totalPages={totalPages}
                page={query.page}
                onPageChange={(page) => changeQuery({page})}
                isLoading={isLoadingList}
            >
                <thead>
                <tr>
                    {COLUMNS.map(({key, labelKey, className}) => (
                        <th key={key} className={`${styles.sortable} ${className ?? ""}`} onClick={() => handleSort(key)}>
                            {t(labelKey)} {renderSortIcon(key)}
                        </th>
                    ))}
                    <th className={styles.colActions}></th>
                </tr>
                </thead>
                <tbody>
                {files.length === 0 ? (
                    <tr>
                        <td colSpan={COLUMNS.length + 1} className={styles.empty}>
                            {!isLoadingList && t(isFiltered || query.keyword ? "search.noResults" : "files.empty")}
                        </td>
                    </tr>
                ) : (
                    files.map((file) => (
                        <Fragment key={file.id}>
                        <tr className={styles.row} onClick={(event) => handleRowClick(event, file.id)}>
                            <td className={styles.tableData}>
                                <Link to={`/files/${file.id}`} className={styles.fileLink} title={t("files.openDetail")}>
                                    <FileInfo file={file} />
                                </Link>
                                {file.pastVersionCount > 0 && (
                                    <button
                                        type="button"
                                        className={styles.pastToggle}
                                        aria-expanded={file.id in pastVersions}
                                        onClick={() => togglePastVersions(file)}
                                    >
                                        <i className={`bi ${file.id in pastVersions ? "bi-chevron-down" : "bi-chevron-right"}`}></i>
                                        {t("files.pastVersions", {count: file.pastVersionCount})}
                                    </button>
                                )}
                            </td>
                            <td className={styles.tableData}>{file.projectName || t("common.notSet")}</td>
                            <td className={styles.tableData}>
                                {file.tags && file.tags.map((tag, index) => <Badge key={index}>{tag}</Badge>)}
                            </td>
                            <td className={styles.tableData}>{formatVersion(file.version)}</td>
                            <td className={styles.tableData}>{new Date(file.uploadedAt).toLocaleString(locale)}</td>
                            <td className={styles.tableData}><UserInfo user={file.user} /></td>
                            <td className={styles.actionCell} data-row-ignore>
                                <ItemDropdownMenu id={`dropdown-${file.id}`}>
                                    <Dropdown.Item
                                        as={Link}
                                        to={`/files/${file.id}`}
                                        state={{edit: true}}
                                        disabled={!file.editable}
                                    >
                                        <i className="bi bi-pencil me-2 text-secondary"></i> {t("common.edit")}
                                    </Dropdown.Item>
                                    <Dropdown.Item disabled={!file.parentName}>
                                        <i className="bi bi-folder2-open me-2 text-secondary"></i>{t("files.parentProject", {name: file.parentName || t("common.notSet")})}
                                    </Dropdown.Item>
                                    <Dropdown.Item
                                        onClick={() => handleDownload(file)}
                                        disabled={downloadingId !== null}
                                    >
                                        <i className="bi bi-download me-2 text-secondary"></i> {t("common.download")}
                                    </Dropdown.Item>
                                    <Dropdown.Divider />
                                    <Dropdown.Item
                                        className={file.editable ? "text-danger" : ""}
                                        onClick={() => setDeleteTarget(file)}
                                        disabled={!file.editable}
                                    >
                                        <i className="bi bi-trash me-2"></i> {t("common.delete")}
                                    </Dropdown.Item>
                                </ItemDropdownMenu>
                            </td>
                        </tr>
                        {file.id in pastVersions && (
                            <PastVersionRows
                                versions={pastVersions[file.id]}
                                columnCount={COLUMNS.length + 1}
                                downloadingId={downloadingId}
                                onDownload={handleDownload}
                            />
                        )}
                        </Fragment>
                    ))
                )}
                </tbody>
            </PagingTable>

            <ExclamationModal
                title={t("files.deleteTitle")}
                isOpen={deleteTarget !== null}
                confirmDisabled={isDeleting}
                onConfirm={handleDeleteConfirm}
                onCancel={handleDeleteCancel}
                confirmButtonText={isDeleting ? t("common.deleting") : t("common.delete")}
                size="sm"
            >
                {tRich("files.deleteConfirm", {
                    name: <strong key="name">{deleteTarget?.name}</strong>,
                    version: deleteTarget && formatVersion(deleteTarget.version),
                })}
                {" "}{t("common.irreversible")}
            </ExclamationModal>
        </div>
    );
}

/** 一覧の行の下に開く、過去の版の行。versions が null の間は読み込み中 */
function PastVersionRows({versions, columnCount, downloadingId, onDownload}) {
    const {t, locale} = useI18n();

    if (versions === null) {
        return (
            <tr className={styles.pastRow}>
                <td colSpan={columnCount} className={styles.pastMessage} role="status">{t("common.loading")}</td>
            </tr>
        );
    }

    return versions.map((version) => (
        <tr key={version.id} className={styles.pastRow}>
            <td className={`${styles.tableData} ${styles.pastName}`}>
                <Link to={`/files/${version.id}`} title={t("files.openDetail")}>{version.name}</Link>
            </td>
            <td className={styles.tableData}></td>
            <td className={styles.tableData}></td>
            <td className={styles.tableData}>{formatVersion(version.version)}</td>
            <td className={styles.tableData}>{new Date(version.uploadedAt).toLocaleString(locale)}</td>
            <td className={styles.tableData}><UserInfo user={version.user}/></td>
            <td className={styles.actionCell}>
                <button
                    type="button"
                    className={styles.pastDownload}
                    aria-label={t("common.download")}
                    title={t("common.download")}
                    onClick={() => onDownload(version)}
                    disabled={downloadingId !== null}
                >
                    <i className="bi bi-download"></i>
                </button>
            </td>
        </tr>
    ));
}

function withoutKey(object, key) {
    return Object.fromEntries(Object.entries(object).filter(([current]) => current !== String(key)));
}
