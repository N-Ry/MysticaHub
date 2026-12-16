import {useState} from "react";
import {Button} from "../../Buttons/Buttons.jsx";
import {Modal} from "../../Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import styles from "./FilterBar.module.css";

const toEmpty = (filters) => Object.fromEntries(
    Object.entries(filters).map(([name, value]) => [name, Array.isArray(value) ? [] : ""])
);

/** 絞り込みの条件を選ぶモーダル。開くたびに、反映中の条件から選び直す */
export default function FilterModal({filters, renderFilters, onApply, onClose}) {
    const {t} = useI18n();
    const [draft, setDraft] = useState(filters);

    const change = (changes) => setDraft((current) => ({...current, ...changes}));

    // 選択肢を閉じるための Escape で、モーダルまで閉じないようにする
    const handleKeyDown = (event) => {
        if (event.key === "Escape" && event.target.getAttribute("aria-expanded") === "true") {
            event.stopPropagation();
        }
    };

    return (
        <Modal
            isOpen
            title={t("search.filter")}
            icon="bi-funnel"
            size="sm"
            onClose={onClose}
            footer={
                <>
                    <Button variant="secondary" onClick={() => setDraft(toEmpty(filters))}>{t("search.reset")}</Button>
                    <Button onClick={() => onApply(draft)}>{t("search.apply")}</Button>
                </>
            }
        >
            <div className={styles.fields} onKeyDown={handleKeyDown}>
                {renderFilters(draft, change)}
            </div>
        </Modal>
    );
}
