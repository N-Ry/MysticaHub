import { useState, useEffect } from 'react';
import { useInputState } from "../../../../hooks/useInputState.js";
import { getFiles, getSuggestions } from '../../../../api/fileApi.js';
import FilterForm from "../FilterForm/FilterForm.jsx";
import PagingTable from "../../../../components/common/Table/PagingTable/PagingTable.jsx";
import FileInfo from "../../../../components/common/File/FileInfo/FileInfo.jsx";
import { Dropdown } from "react-bootstrap";
import ItemDropdownMenu from "../../../../components/common/Table/ItemDropdownMenu/ItemDropdownMenu.jsx";
import FilterableSearchBox from "../../../../components/common/Form/FilterableSearchBox/FilterableSearchBox.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import styles from "./FileList.module.css";
import Caption from "../../../../components/layouts/Caption/Caption.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";

const PAGE_SIZE = 10;

export default function FileList({ refreshKey }) {
    const {showError} = useError();
    const filterState = useInputState({ project: {name: "", id: null, createdAt: null,}, tags: [], version: "ALL" });
    const [files, setFiles] = useState([]);
    const [currentPage, setCurrentPage] = useState(1);
    const [totalPages, setTotalPages] = useState(1);
    const [isLoadingList, setIsLoadingList] = useState(true);
    const [searchQuery, setSearchQuery] = useState("");
    const [sortBy, setSortBy] = useState('id');
    const [sortDirection, setSortDirection] = useState('ASC');
    const [suggestions, setSuggestions] = useState([]);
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

        return sortDirection === 'ASC' ? <i className="bi bi-chevron-up ms-1"></i> : <i className="bi bi-chevron-down ms-1"></i>;
    };

    useEffect(() => {
        fetchFiles();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [refreshKey]);

    return (
        <div className={styles.listSection}>
            <div className={styles.listHeader}>
                <Caption description={"View and manage your uploaded files."}>
                    List of Uploaded Files
                </Caption>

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
            </div>

            <PagingTable totalPages={totalPages} page={currentPage} onPageChange={handlePageChange} isLoading={isLoadingList}>
                <thead>
                <tr>
                    <th style={{ width: '320px', cursor: 'pointer' }} onClick={() => handleSort('name')}>
                        File {renderSortIcon('name')}
                    </th>
                    <th style={{ cursor: 'pointer' }} onClick={() => handleSort('project.name')}>
                        Project {renderSortIcon('project.name')}
                    </th>
                    <th style={{ cursor: 'pointer' }} onClick={() => handleSort('tags')}>
                        Tags {renderSortIcon('tags')}
                    </th>
                    <th style={{ cursor: 'pointer' }} onClick={() => handleSort('version')}>
                        Version {renderSortIcon('version')}
                    </th>
                    <th style={{ cursor: 'pointer' }} onClick={() => handleSort('uploadedAt')}>
                        Date Uploaded {renderSortIcon('uploadedAt')}
                    </th>
                    <th style={{ width: '240px',  cursor: 'pointer'}} onClick={() => handleSort('userId')}>
                        User {renderSortIcon('userId')}
                    </th>
                    <th style={{ width: '60px' }}></th>
                </tr>
                </thead>
                <tbody>
                {files.length === 0 ? (
                    <tr><td colSpan="7" className="text-center text-secondary">ファイルがありません</td></tr>
                ) : (
                    files.map((file) => (
                        <tr key={file.id}>
                            <td className={styles.tableData}><FileInfo file={file} /></td>
                            <td className={styles.tableData}>{file.projectName || "Project Name Here"}</td>
                            <td className={styles.tableData}>
                                {file.tags && file.tags.map((tag, index) => <Badge key={index}>{tag}</Badge>)}
                            </td>
                            <td className={styles.tableData}>{"ver. " + Math.trunc(file.version / 1000) + "." + Math.trunc(file.version % 1000)}</td>
                            <td className={styles.tableData}>{new Date(file.uploadedAt).toLocaleString()}</td>
                            <td className={styles.tableData}><UserInfo user={file.user} /></td>
                            <td className={styles.actionCell}>
                                <ItemDropdownMenu id={`dropdown-${file.id}`}>
                                    <Dropdown.Item><i className="bi bi-pencil me-2 text-secondary"></i> 編集</Dropdown.Item>
                                    <Dropdown.Item disabled={!file.parentName}>
                                        <i className="bi bi-folder2-open me-2 text-secondary"></i>親プロジェクト ({file.parentName || '未設定'})
                                    </Dropdown.Item>
                                    <Dropdown.Item onClick={() => alert(`ファイル ${file.id} をダウンロードします`)}>
                                        <i className="bi bi-download me-2 text-secondary"></i> ダウンロード
                                    </Dropdown.Item>
                                    <Dropdown.Divider />
                                    <Dropdown.Item className="text-danger" onClick={() => console.log('Delete', file.id)}>
                                        <i className="bi bi-trash me-2"></i> 削除
                                    </Dropdown.Item>
                                </ItemDropdownMenu>
                            </td>
                        </tr>
                    ))
                )}
                </tbody>
            </PagingTable>
        </div>
    );
}
