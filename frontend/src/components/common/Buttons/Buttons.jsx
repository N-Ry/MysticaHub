import styles from "./Buttons.module.css";
import {useI18n} from "../../../i18n/index.js";

const VARIANT_CLASS = {
    primary: styles.primary,
    secondary: styles.secondary,
    danger: styles.danger,
    ghost: styles.ghost,
};

/**
 * 共通ボタン。variant（primary / secondary / danger / ghost）で見た目を切り替える。
 * 既定は type="button"（フォーム内で意図せず submit しないように）。
 */
export function Button({
                           children,
                           variant = "primary",
                           size = "md",
                           type = "button",
                           className = "",
                           ...props
                       }) {
    const classes = [
        styles.btn,
        VARIANT_CLASS[variant],
        size === "sm" ? styles.sm : "",
        className,
    ].filter(Boolean).join(" ");

    return (
        <button type={type} className={classes} {...props}>
            {children}
        </button>
    );
}

export const SubmitButton = ({type = "submit", ...props}) => (
    <Button variant="primary" type={type} {...props}/>
);

export const SecondaryButton = (props) => (
    <Button variant="secondary" {...props}/>
);

export const CancelButton = (props) => (
    <Button variant="secondary" {...props}/>
);

export const DangerButton = (props) => (
    <Button variant="danger" {...props}/>
);

export function CloseButton({onClick, disabled = false, label}) {
    const {t} = useI18n();

    return (
        <button
            type="button"
            onClick={onClick}
            className={styles.closeBtn}
            disabled={disabled}
            aria-label={label ?? t("common.close")}
        >
            <i className="bi bi-x-lg"></i>
        </button>
    );
}
