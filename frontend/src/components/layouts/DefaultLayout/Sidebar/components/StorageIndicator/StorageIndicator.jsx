import styles from "./StorageIndicator.module.css"
import {useI18n} from "../../../../../../i18n/index.js";

export default function StorageIndicator({isCollapsed}) {
    const {t} = useI18n();
    return(
        <div className={`${styles.storage} ${isCollapsed ? styles.collapsed : ""}`}>
            <div className={styles.header}>
                <div className={styles.title}>
                    <i className="bi bi-cloud"></i>
                    <span className={styles.text}>
                        {t("nav.storage")}
                    </span>
                </div>
                <span className={`${styles.percentage} ${styles.text}`}>
                    72%
                </span>
            </div>

            <div className={styles.progress}>
                <div className={styles.progressBar} style={{width: "72%"}}/>
            </div>

            <div className={styles.info}>
                <span className={styles.text}>
                    {t("nav.storageUsed", {size: "72.4 GB"})}
                </span>
                <span className={styles.text}>
                    100 GB
                </span>
            </div>
        </div>
    )
}
