import styles from "./FilterableSearchBox.module.css";
import {useEffect, useRef, useState} from "react";
import {useI18n} from "../../../../i18n/index.js";

export default function FilterableSearchBox({
                                                onSubmit,
                                                hasFilter,
                                                filterForm,
                                                onFilterCleared,
                                                filterNotification,
                                                suggestions = [],
                                                onFetchSuggestions
}) {
    const {t} = useI18n();
    const [searchQuery, setSearchQuery] = useState('');
    const [isHistoryOpen, setIsHistoryOpen] = useState(false);
    const [isDetailSearchOpen, setIsDetailSearchOpen] = useState(false);

    const searchRef = useRef(null);
    const detailRef = useRef(null);

    const [searchHistory, setSearchHistory] = useState(() => {
        const saved = localStorage.getItem('file_search_history');
        return saved ? JSON.parse(saved) : []; //[cite: 1]
    });

    const saveToHistory = (query) => {
        if (!query.trim()) return;
        const newHistory = [query, ...searchHistory.filter(item => item !== query)].slice(0, 5); // 最大5件[cite: 1]
        setSearchHistory(newHistory);
        localStorage.setItem('file_search_history', JSON.stringify(newHistory)); //[cite: 1]
    };

    const removeFromHistory = (e, itemToRemove) => {
        e.stopPropagation(); //[cite: 1]
        const newHistory = searchHistory.filter(item => item !== itemToRemove); //[cite: 1]
        setSearchHistory(newHistory);
        localStorage.setItem('file_search_history', JSON.stringify(newHistory)); //[cite: 1]
    };

    const handleSearchSubmit = (event, query = searchQuery) => {
        event.preventDefault(); //[cite: 1]

        if (!(query === searchQuery)) {
            saveToHistory(query); //[cite: 1]
            setSearchQuery(query); //[cite: 1]
        } else {
            saveToHistory(searchQuery);
        }

        setIsHistoryOpen(false); //[cite: 1]
        setIsDetailSearchOpen(false); //[cite: 1]

        onSubmit(query); //[cite: 1]
    }

    const handleInputChange = (e) => {
        const newValue = e.target.value;

        if (onFetchSuggestions) {
            onFetchSuggestions(newValue);
        }

        setSearchQuery(newValue)
    }

    const filteredHistory = searchHistory.filter(item =>
        item.toLowerCase().includes(searchQuery.toLowerCase())
    ).slice(0, 5);

    const filteredSuggestions = suggestions.filter(item =>
        item.toLowerCase().includes(searchQuery.toLowerCase()) &&
        !searchHistory.includes(item)
    ).slice(0, 5);

    useEffect(() => {
        const handleClickOutside = (event) => {
            if (!document.body.contains(event.target)) {
                return;
            }

            if (searchRef.current && !searchRef.current.contains(event.target)) {
                setIsHistoryOpen(false); //[cite: 1]
            }
            if (detailRef.current && !detailRef.current.contains(event.target)) {
                setIsDetailSearchOpen(false); //[cite: 1]
            }
        };

        document.addEventListener('mousedown', handleClickOutside); //[cite: 1]

        return () => document.removeEventListener('mousedown', handleClickOutside); //[cite: 1]
    }, []);

    return (
        <div className={styles.searchToolbar} ref={searchRef}>
            <form onSubmit={handleSearchSubmit} className={styles.searchForm}>

                {/* Search Input */}
                <div className={styles.searchInputWrapper}>
                    <i className="bi bi-search"></i>
                    <input
                        type="text"
                        className={styles.searchInput}
                        placeholder={t("search.placeholder")}
                        value={searchQuery}
                        onChange={handleInputChange}
                        onFocus={() => setIsHistoryOpen(true)}
                    />

                    {/* toggle button */}
                    {hasFilter &&
                        <button
                            type="button"
                            className={styles.detailToggleBtn}
                            onClick={() => setIsDetailSearchOpen(!isDetailSearchOpen)}
                            title={t("search.advanced")}
                        >
                            <i className="bi bi-sliders"></i>
                            {filterNotification && <span className={styles.filterActiveDot}></span>}
                        </button>
                    }
                </div>

                {/* Dropdown: Suggestion & Recent */}
                {isHistoryOpen && (filteredHistory.length > 0 || filteredSuggestions.length > 0) && (
                    <div className={styles.historyDropdown}>

                        {/* Suggestion Section */}
                        {filteredSuggestions.length > 0 && (
                            <>
                                <div className={styles.historyHeader}>{t("search.suggestion")}</div>
                                {filteredSuggestions.map((item, index) => (
                                    <div
                                        key={`pred-${index}`}
                                        className={styles.historyItem}
                                        onClick={(e) => handleSearchSubmit(e, item)}
                                    >
                                        <span>
                                            <i className="bi bi-search me-2"></i>
                                            {item}
                                        </span>
                                    </div>
                                ))}
                            </>
                        )}

                        {/* Divider */}
                        {filteredHistory.length > 0 && filteredSuggestions.length > 0 && (
                            <hr style={{ border: 'none', borderTop: '1px solid var(--border-subtle)', margin: '0' }} />
                        )}

                        {/* Recent Section */}
                        {filteredHistory.length > 0 && (
                            <>
                                <div className={styles.historyHeader}>{t("search.recent")}</div>
                                {filteredHistory.map((item, index) => (
                                    <div
                                        key={`hist-${index}`}
                                        className={styles.historyItem}
                                        onClick={(e) => handleSearchSubmit(e, item)}
                                    >
                                        <span><i className="bi bi-clock-history me-2"></i>{item}</span>
                                        <button
                                            type="button"
                                            className={styles.historyDeleteBtn}
                                            onClick={(e) => removeFromHistory(e, item)}
                                        >
                                            <i className="bi bi-x"></i>
                                        </button>
                                    </div>
                                ))}
                            </>
                        )}

                    </div>
                )}
            </form>

            {/* SearchDetails */}
            {isDetailSearchOpen && (
                <div className={styles.detailSearchBox} ref={detailRef}>
                    <div className={styles.detailHeader}>
                        <h4>{t("search.filter")}</h4>
                        <button
                            type="button"
                            className={styles.closeBtn}
                            onClick={() => setIsDetailSearchOpen(false)}
                        >
                            <i className="bi bi-x-lg"></i>
                        </button>
                    </div>

                    {/* filterForm に余白を持たせるラッパーを追加 */}
                    <div className={styles.detailBody}>
                        {filterForm}
                    </div>

                    <div className={styles.detailFooter}>
                        <button
                            type="button"
                            className={styles.clearBtn}
                            onClick={onFilterCleared}>
                            {t("search.reset")}
                        </button>
                        <button
                            type="button"
                            className={styles.applyBtn}
                            onClick={(e) => {
                                handleSearchSubmit(e)
                            }
                            }>
                            {t("search.apply")}
                        </button>
                    </div>
                </div>
            )}
        </div>
    )
}
