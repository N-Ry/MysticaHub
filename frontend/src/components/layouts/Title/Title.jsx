import styles from "./Title.module.css";

export default function Title({children, subtitle}) {
    return (
        <div>
            <h1 className={styles.title}>
                {children}
            </h1>
            {subtitle && (
                <p className={styles.subtitle}>
                    {subtitle}
                </p>
            )}
        </div>
    )
}
