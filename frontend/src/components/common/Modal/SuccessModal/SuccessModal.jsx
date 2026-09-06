import styles from "./SucessModal.module.css";
import {useEffect} from "react";

export default function SuccessModal({children, title, actions, isOpen, onClose}) {
    const handleBackdropClick = (event) => {
        if (event.target === event.currentTarget) {
           onClose();
        }
    };

    useEffect(() => {
        const handleKeyDown = (e) => {
            if (e.key === 'Escape') {
                onClose();
            }
        };

        window.addEventListener('keydown', handleKeyDown);
        return () => {
            window.removeEventListener('keydown', handleKeyDown);
        };
    }, [isOpen, onClose]);

    if (!isOpen) {
        return null;
    }

    return (
        <div className={styles.backdrop} onClick={handleBackdropClick}>
            <div className={`${styles.content} ${styles.layout}`}>
                <div className={styles.body}>
                    <i className={`bi bi-check-circle-fill ${styles.icon}`}></i>
                    <h3 className={styles.title}>
                        {title}
                    </h3>
                    <p className={styles.text}>
                        {children}
                    </p>
                    {actions}
                </div>
            </div>
        </div>
    )
}
