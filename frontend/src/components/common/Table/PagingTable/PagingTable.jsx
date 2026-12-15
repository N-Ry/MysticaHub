
import styles from "./PagingTable.module.css"
import {useI18n} from "../../../../i18n/index.js";

export default function PagingTable({children, totalPages, page, onPageChange, isLoading}) {
    const {t} = useI18n();
    function getPageNumbers() {
        const pages = [];
        const currentPage = page;

        // 7ページ以下なら全部表示
        if (totalPages <= 7) {
            for (let i = 1; i <= totalPages; i++) {
                pages.push(i);
            }
            return pages;
        }

        // 最初のページ
        pages.push(1);

        if (currentPage <= 4) { // 現在ページが前半
            pages.push(2);
            pages.push(3);
            pages.push(4);
            pages.push(5);
            pages.push("...");
            pages.push(totalPages);
        } else if (currentPage >= totalPages - 3) { // 現在ページが後半
            pages.push("...");
            pages.push(totalPages - 4);
            pages.push(totalPages - 3);
            pages.push(totalPages - 2);
            pages.push(totalPages - 1);
            pages.push(totalPages);
        } else {    // 現在ページが中央
            pages.push("...");
            pages.push(currentPage - 1);
            pages.push(currentPage);
            pages.push(currentPage + 1);
            pages.push("...");
            pages.push(totalPages);
        }

        return pages;
    }

    function handlePageChange(pageNumber) {
        if (pageNumber === "...") {
            return;
        }

        onPageChange(pageNumber);
    }

    // page は 1 始まり
    function handlePrevious() {
        if (page > 1) {
            onPageChange(page - 1);
        }
    }

    function handleNext() {
        if (page < totalPages) {
            onPageChange(page + 1);
        }
    }

    return (
        <div className={styles.card}>
            {/* テーブルの枠組みは常に表示し続ける */}
            <div className={styles.tableContainerWrapper}>
                {isLoading && (
                    <div className={styles.loadingOverlay}>
                        <div className={styles.spinner}>{t("common.loading")}</div>
                    </div>
                )}

                <div className={styles.tableWrapper}>
                    <table>
                        {children}
                    </table>
                </div>
            </div>

            {/* Pagination */}
            <div className={styles.pagination}>
                <span className={styles.paginationInfo}>
                    {totalPages > 0 ? t("table.page", {page, total: totalPages}) : t("table.noEntries")}
                </span>
                <div className={styles.paginationButtons}>
                    {/* Previous */}
                    <button
                        type="button"
                        className={styles.paginationArrow}
                        onClick={handlePrevious}
                        disabled={page === 1}
                        aria-label={t("table.previous")}
                    >
                        <i className="bi bi-chevron-left"></i>
                    </button>

                    {/* Page numbers */}
                    <div className={styles.paginationPages}>
                        {getPageNumbers().map((pageNumber, index) => {
                                if (pageNumber === "...") {
                                    return (
                                        <span
                                            key={`ellipsis-${index}`}
                                            className={styles.paginationEllipsis}
                                        >
                                            ...
                                        </span>
                                    );
                                }

                                const isCurrent = pageNumber === page;

                                return (
                                    <button
                                        key={pageNumber}
                                        type="button"
                                        className={`${styles.paginationPage} ${isCurrent ? styles.active : ""}`}
                                        onClick={() => handlePageChange(pageNumber)}
                                    >
                                        {pageNumber}
                                    </button>
                                );
                            }
                        )}
                    </div>

                    {/* Next */}
                    <button
                        type="button"
                        className={styles.paginationArrow}
                        onClick={handleNext}
                        disabled={page >= totalPages}
                        aria-label={t("table.next")}
                    >
                        <i className="bi bi-chevron-right"></i>
                    </button>
                </div>
            </div>
        </div>
    )
}
