import styles from "./SearchBox.module.css"
import {useI18n} from "../../../../../../i18n/index.js";

export default function SearchBox() {
    const {t} = useI18n();
    return(
        <div className={styles.searchBox}>
            <i className="bi bi-search"></i>
            <input type="text" placeholder={t("topbar.search")}/>
        </div>
    )
}
