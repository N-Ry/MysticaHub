import styles from "./Logo.module.css";
import logo from "../../../../../../assets/images/icon.png"

export default function Logo({isCollapsed}) {
    return(
        <div className={`${styles.logo} ${isCollapsed ? styles.collapsed : ""}`}>
            <img src={logo}
                 className={styles.icon}
                 alt="icon"/>
            <span className={styles.text}>
                MysticaHub
            </span>
        </div>
    )
}
