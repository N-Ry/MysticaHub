import styles from "./Title.module.css";

export default function Title({children, subtitle = ""}) {
    return (
        <div className={styles.header}>
            <h1 className={styles.title}>
                {children}
            </h1>
            <p className={styles.subtitle}>
                {subtitle}
            </p>
        </div>
    )
}
