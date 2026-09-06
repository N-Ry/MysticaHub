import styles from "./StatusBadge.module.css"

export default function StatusBadge({status}) {
    const locked = () => {
        return (
            <span className={`${styles.badge} ${styles.locked}`}>
                Locked
            </span>
        )
    }

    const enabled = () => {
        return (
            <span className={`${styles.badge} ${styles.active}`}>
                Active
            </span>
        )
    }

    const disabled = () => {
        return (
            <span className={`${styles.badge} ${styles.disabled}`}>
                Disabled
            </span>
        )
    }

    switch (status) {
        case "enabled":
            return enabled();
        case "locked":
            return locked();
        case "disabled":
            return disabled();
        default:
            return ""
    }
}
