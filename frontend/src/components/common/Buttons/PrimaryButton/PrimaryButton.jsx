import styles from "./PrimaryButton.module.css";

export default function PrimaryButton({children, onClick, disabled, type = "submit"}){
    return (
        <button
            type={type}
            className={`${styles.btn} btn`}
            onClick={onClick}
            disabled={disabled}>
            {children}
        </button>
    )
}
