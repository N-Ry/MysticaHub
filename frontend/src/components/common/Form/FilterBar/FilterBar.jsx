import {useEffect, useRef, useState} from "react";
import {Button} from "../../Buttons/Buttons.jsx";
import FilterModal from "./FilterModal.jsx";
import {useI18n} from "../../../../i18n/index.js";
import styles from "./FilterBar.module.css";

const SEARCH_DELAY_MS = 300; // 入力が止まってから検索するまでの時間

/**
 * 一覧の上に置く、検索と絞り込みの共通の枠。検索は入力するとすぐに、絞り込みはモーダルの「適用」で反映する。
 * - filters（反映中の条件）を渡すと、モーダルを開くボタンを表示する。使わない条件は空文字か空の配列にする
 * - renderFilters(draft, change) でモーダルの中身を返す。change({名前: 値}) は、適用するまで一覧に反映しない
 * - children には、並び順など枠に直接置くものを渡す
 * - isFiltered は絞り込みが使われているか。onClear では絞り込みと検索語の両方を初期値に戻す
 * - count（件数）と actions（ボタン）は右端に表示する
 */
export default function FilterBar({
                                      placeholder,
                                      onSearch,
                                      filters,
                                      renderFilters,
                                      onApply,
                                      isFiltered = false,
                                      onClear,
                                      count,
                                      actions,
                                      children,
                                  }) {
    const {t} = useI18n();
    const [input, setInput] = useState("");
    const [isModalOpen, setIsModalOpen] = useState(false);
    const timer = useRef(null);
    const activeCount = Object.values(filters ?? {}).filter((value) => value.length > 0).length;

    useEffect(() => () => clearTimeout(timer.current), []);

    const search = (value, delay) => {
        clearTimeout(timer.current);
        timer.current = setTimeout(() => onSearch(value.trim()), delay);
    };

    const handleChange = (event) => {
        setInput(event.target.value);
        search(event.target.value, SEARCH_DELAY_MS);
    };

    // 別のフォームの中でも使えるよう form にはせず、Enter での外側の送信も止める
    const handleKeyDown = (event) => {
        if (event.key !== "Enter" || event.nativeEvent.isComposing) return;

        event.preventDefault();
        search(input, 0);
    };

    const handleClearInput = () => {
        setInput("");
        search("", 0);
    };

    const handleClearAll = () => {
        clearTimeout(timer.current);
        setInput("");
        onClear();
    };

    const handleApply = (draft) => {
        setIsModalOpen(false);
        onApply(draft);
    };

    return (
        <div className={styles.bar} role="search">
            <div className={styles.search}>
                <i className="bi bi-search" aria-hidden="true"></i>
                <input
                    type="text"
                    placeholder={placeholder}
                    aria-label={placeholder}
                    value={input}
                    onChange={handleChange}
                    onKeyDown={handleKeyDown}
                />
                {input && (
                    <button
                        type="button"
                        className={styles.clear}
                        aria-label={t("search.clearKeyword")}
                        onClick={handleClearInput}
                    >
                        <i className="bi bi-x-lg"></i>
                    </button>
                )}
            </div>

            {filters && (
                <button
                    type="button"
                    className={`${styles.filterButton} ${activeCount > 0 ? styles.active : ""}`}
                    title={t("search.filter")}
                    aria-label={activeCount > 0 ? `${t("search.filter")} (${activeCount})` : t("search.filter")}
                    aria-haspopup="dialog"
                    onClick={() => setIsModalOpen(true)}
                >
                    <i className="bi bi-funnel" aria-hidden="true"></i>
                    {activeCount > 0 && <span className={styles.activeCount}>{activeCount}</span>}
                </button>
            )}

            {children}

            {onClear && (input || isFiltered) && (
                <Button variant="ghost" size="sm" onClick={handleClearAll}>{t("search.clear")}</Button>
            )}

            {(count || actions) && (
                <div className={styles.end}>
                    {count && <span className={styles.count} role="status">{count}</span>}
                    {actions}
                </div>
            )}

            {isModalOpen && (
                <FilterModal
                    filters={filters}
                    renderFilters={renderFilters}
                    onApply={handleApply}
                    onClose={() => setIsModalOpen(false)}
                />
            )}
        </div>
    );
}

/** プルダウンの絞り込み。options は {value, label}。allLabel を渡すと、絞り込まない選択肢（空文字）を先頭に加える */
export function FilterSelect({label, allLabel, value, onChange, options}) {
    return (
        <div className={styles.select}>
            <select
                className={styles.control}
                aria-label={label}
                value={value}
                onChange={(event) => onChange(event.target.value)}
            >
                {allLabel && <option value="">{allLabel}</option>}
                {options.map((option) => (
                    <option key={option.value} value={option.value}>{option.label}</option>
                ))}
            </select>
            <i className="bi bi-chevron-down" aria-hidden="true"></i>
        </div>
    );
}

/** 見出し付きの FilterSelect。モーダルの中で使う */
export function FilterField(props) {
    return (
        <div className={styles.field}>
            <span aria-hidden="true">{props.label}</span>
            <FilterSelect {...props}/>
        </div>
    );
}
