import styles from "./Buttons.module.css";

export const SubmitButton = ({children, onClick, disabled = false, type = "submit"}) => {
    return (
        <button
            type={type}
            className={`${styles.btn} ${styles.submitBtn}`}
            onClick={onClick}
            disabled={disabled}>
            {children}
        </button>
    )
}

export const CancelButton = ({children, onClick, disabled = false, type = "submit"}) => {
    return (
        <button
            type={type}
            className={`${styles.btn} ${styles.cancelBtn}`}
            onClick={onClick}
            disabled={disabled}>
            {children}
        </button>
    )
}

export const DangerButton = ({children, onClick, disabled = false, type = "submit"}) => {
    return (
        <button
            type={type}
            className={`${styles.btn} ${styles.dangerBtn}`}
            onClick={onClick}
            disabled={disabled}>
            {children}
        </button>
    )
}


export const CloseButton = ({onClick, disabled = false}) => {
    return (
        <button
            onClick={onClick}
            className={`${styles.btn} ${styles.closeBtn}`}
            disabled={disabled}
        >
            <i className="bi bi-x-lg"></i>
        </button>
    )
}
