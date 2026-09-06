import styles from "./Badge.module.css"

export default function Badge({children}) {
    if (children==="") return null;

    return (
        <span className={styles.badge}>
            {children}
        </span>
    )
}
