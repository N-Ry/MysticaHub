import styles from "./CollapseButton.module.css"
import {useI18n} from "../../../../../../i18n/index.js";

export default function CollapseButton({isCollapsed, onMenuClick}) {
    const {t} = useI18n();
    return(
        <button type="button"
                className={`${styles.button} ${isCollapsed ? styles.collapsed : ""}`}
                onClick={onMenuClick}>
            <i className="bi bi-chevron-left"></i>
            <span>
                {t("nav.collapse")}
            </span>
        </button>
    )
}
