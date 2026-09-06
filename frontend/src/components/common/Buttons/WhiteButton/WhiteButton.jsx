import styles from "./WhiteButton.module.css";

export default function WhiteButton({children, onClick, disabled, type = "submit"}) {
    return (
        <button
            type={type}
            className={styles.btn}
            onClick={onClick}
            disabled={disabled}>
            {children}
        </button>
    )
}
