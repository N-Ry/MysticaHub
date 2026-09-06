import styles from "./Caption.module.css";

export default function Caption({children, description}) {
    return (
            <div>
                <h2 className={styles.title}>
                    {children}
                </h2>
                {description &&
                    <p className={styles.description}>
                        {description}
                    </p>
                }
            </div>
        )
}
