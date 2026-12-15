import {useI18n} from "../../../../../../i18n/index.js";
import {useTheme} from "../../../../../../utils/theme.js";
import styles from "../Notification/Notification.module.css";

export default function ThemeToggle() {
    const {t} = useI18n();
    const {resolvedTheme, setTheme} = useTheme();

    const isDark = resolvedTheme === "dark";
    const label = t(isDark ? "topbar.toLight" : "topbar.toDark");

    return (
        <button
            type="button"
            className={styles.button}
            onClick={() => setTheme(isDark ? "light" : "dark")}
            aria-label={label}
            title={label}
        >
            <i className={`bi ${isDark ? "bi-sun" : "bi-moon-stars"}`}></i>
        </button>
    );
}
