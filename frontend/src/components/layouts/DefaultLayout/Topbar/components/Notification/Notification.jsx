import styles from "./Notification.module.css"
import {useI18n} from "../../../../../../i18n/index.js";

export default function Notification() {
    const {t} = useI18n();
    return (
        <button type="button" className={styles.button} aria-label={t("topbar.notifications")}>
            <i className="bi bi-bell"></i>
        </button>
    )
}
