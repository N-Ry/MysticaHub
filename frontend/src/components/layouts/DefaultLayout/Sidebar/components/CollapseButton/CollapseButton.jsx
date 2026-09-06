import styles from "./CollapseButton.module.css"

export default function CollapseButton({isCollapsed, onMenuClick}) {
    return(
        <button type="button"
                className={`${styles.button} ${isCollapsed ? styles.collapsed : ""}`}
                onClick={onMenuClick}>
            <i className="bi bi-chevron-left"></i>
            <span>
                Collapse
            </span>
        </button>
    )
}
