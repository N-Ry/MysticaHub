import styles from "./Badge.module.css";

const VARIANT_CLASS = {
    success: styles.success,
    warning: styles.warning,
    danger: styles.danger,
    neutral: styles.neutral,
};

/**
 * ピル型のラベル。variant で色を切り替える（success / warning / danger / neutral）。
 */
export default function Badge({children, variant = "success", className = ""}) {
    if (children === "" || children == null) return null;

    const classes = [styles.badge, VARIANT_CLASS[variant], className].filter(Boolean).join(" ");

    return (
        <span className={classes}>
            {children}
        </span>
    );
}
