import styles from "./Notification.module.css"

export default function Notification() {
    return (
        <button type="button" className={styles.button}>
            <i className="bi bi-bell"></i>
        </button>
    )
}
