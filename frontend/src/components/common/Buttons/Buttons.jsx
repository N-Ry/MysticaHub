import styles from "./Buttons.module.css";
import {useI18n} from "../../../i18n/index.js";

const VARIANT_CLASS = {
    primary: styles.primary,
    secondary: styles.secondary,
    danger: styles.danger,
    ghost: styles.ghost,
};

const getClasses = (variant, size, className) => [
    styles.btn,
    VARIANT_CLASS[variant],
    size === "sm" ? styles.sm : "",
    className,
].filter(Boolean).join(" ");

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
    return (
        <button type={type} className={getClasses(variant, size, className)} {...props}>
            {children}
        </button>
    );
}

/** ボタンと同じ見た目のリンク。ファイルのダウンロードなど */
export const LinkButton = ({children, variant = "primary", size = "md", className = "", ...props}) => (
    <a className={getClasses(variant, size, className)} {...props}>{children}</a>
);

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
