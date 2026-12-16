import { useState, useEffect } from 'react';
import { Link, useNavigate } from "react-router-dom";
import { useInputState } from "../../../../hooks/useInputState.js";
import { deleteFile, downloadFile, getFiles, getSuggestions } from '../../../../api/fileApi.js';
import FilterForm from "../FilterForm/FilterForm.jsx";
import PagingTable from "../../../../components/common/Table/PagingTable/PagingTable.jsx";
import FileInfo from "../../../../components/common/File/FileInfo/FileInfo.jsx";
import { Dropdown } from "react-bootstrap";
import ItemDropdownMenu from "../../../../components/common/Table/ItemDropdownMenu/ItemDropdownMenu.jsx";
import FilterableSearchBox from "../../../../components/common/Form/FilterableSearchBox/FilterableSearchBox.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import styles from "./FileList.module.css";
import Card from "../../../../components/common/Card/Card.jsx";
import {ExclamationModal} from "../../../../components/common/Modal/Modals.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {formatVersion, saveBlob} from "../../../../utils/fileManager.js";
import {useI18n} from "../../../../i18n/index.js";

const PAGE_SIZE = 10;

const COLUMNS = [
    {key: "name", labelKey: "files.column.file", className: styles.colFile},
    {key: "project.name", labelKey: "files.column.project"},
    {key: "tags", labelKey: "files.column.tags", className: styles.colTags},
    {key: "version", labelKey: "files.column.version"},
    {key: "uploadedAt", labelKey: "files.column.uploadedAt", className: styles.colDate},
    {key: "userId", labelKey: "files.column.user", className: styles.colUser},
];

export default function FileList({ refreshKey }) {
    const {t, tRich, locale} = useI18n();
    const navigate = useNavigate();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const filterState = useInputState({ project: {name: "", id: null, createdAt: null,}, tags: [], version: "ALL" });
    const [files, setFiles] = useState([]);
    const [currentPage, setCurrentPage] = useState(1);
    const [totalPages, setTotalPages] = useState(1);
    const [isLoadingList, setIsLoadingList] = useState(true);
    const [searchQuery, setSearchQuery] = useState("");
    const [sortBy, setSortBy] = useState('id');
    const [sortDirection, setSortDirection] = useState('ASC');
    const [suggestions, setSuggestions] = useState([]);
    const [deleteTarget, setDeleteTarget] = useState(null);
    const [isDeleting, setIsDeleting] = useState(false);
    const [downloadingId, setDownloadingId] = useState(null);
    const [fetchedPrefixes, setFetchedPrefixes] = useState(new Set());

    async function fetchFiles(
        page = currentPage,
        query = searchQuery,
        filter = filterState.value,
        sort = sortBy,
        direction = sortDirection
    ) {
        try {
            setIsLoadingList(true);
            const data = await getFiles(page, PAGE_SIZE, query, filter, sort, direction);
            setFiles(data.content || []);
            setTotalPages(data.totalPages || 1);
        } catch (error) {
            showError(getFriendlyErrorMessage(error))
        } finally {
            setIsLoadingList(false);
        }
    }

    const handleSearch = (query) => {
        setCurrentPage(1);
        setSearchQuery(query);
        fetchFiles(1, query, filterState.value);
    };

    const handleFetchSuggestions = async (query) => {
        if (!query) {
            setSuggestions([]);
            setFetchedPrefixes(new Set());
            return;
        }

        const firstChar = query.charAt(0).toLowerCase();

        if (fetchedPrefixes.has(firstChar)) {
            return;
        }

        setFetchedPrefixes((prev) => new Set(prev).add(firstChar));

        const newFiles = await getSuggestions(firstChar);

        if (newFiles.length > 0) {
            setSuggestions((prev) => Array.from(new Set([...prev, ...newFiles])));
        }
    };

    const handlePageChange = (newPage) => {
        setCurrentPage(newPage);
        fetchFiles(newPage);
    };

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
            handlePageChange(files.length === 1 && currentPage > 1 ? currentPage - 1 : currentPage);
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        } finally {
            setIsDeleting(false);
            setDeleteTarget(null);
        }
    };

    const handleSort = (columnKey) => {
        let newDirection = 'ASC';
        if (sortBy === columnKey) {
            newDirection = sortDirection === 'ASC' ? 'DESC' : 'ASC';
        }
        setSortBy(columnKey);
        setSortDirection(newDirection);
        setCurrentPage(1);
        fetchFiles(1, searchQuery, filterState.value, columnKey, newDirection);
    };

    const renderSortIcon = (columnKey) => {
        if (sortBy !== columnKey) {
            return null;
        }

        return <i className={`bi ${sortDirection === 'ASC' ? "bi-chevron-up" : "bi-chevron-down"} ms-1`}></i>;
    };

    useEffect(() => {
        fetchFiles();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [refreshKey]);

    return (
        <Card
            title={t("files.listTitle")}
            bodyClassName={styles.table}
            actions={
                <div className={styles.searchBoxWrapper}>
                    <FilterableSearchBox
                        filterForm={<FilterForm filter={filterState} />}
                        suggestions={suggestions}
                        onSubmit={handleSearch}
                        hasFilter={true}
                        onFilterCleared={filterState.clear}
                        onFetchSuggestions={handleFetchSuggestions}
                        filterNotification={filterState.hasValue()}
                    />
                </div>
            }
        >
            <PagingTable totalPages={totalPages} page={currentPage} onPageChange={handlePageChange} isLoading={isLoadingList}>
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
                    <tr><td colSpan={COLUMNS.length + 1} className={styles.empty}>{t("files.empty")}</td></tr>
                ) : (
                    files.map((file) => (
                        <tr key={file.id} className={styles.row} onClick={(event) => handleRowClick(event, file.id)}>
                            <td className={styles.tableData}>
                                <Link to={`/files/${file.id}`} className={styles.fileLink} title={t("files.openDetail")}>
                                    <FileInfo file={file} />
                                </Link>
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
        </Card>
    );
}
