import { useEffect, useState } from 'react';
import { useError } from '../../../../context/ErrorContext';
import styles from './ErrorPopup.module.css';

export default function ErrorPopup() {
    const { error, hideError } = useError();
    const [isExiting, setIsExiting] = useState(false);

    const handleClose = () => {
        setIsExiting(true);
        setTimeout(() => {
            hideError();
            setIsExiting(false);
        }, 300);
    };

    useEffect(() => {
        if (!error) {
            return;
        }

        const timer = setTimeout(() => {
            handleClose();
        }, 3500);

        return () => clearTimeout(timer);
    }, [error]);

    if (!error) {
        if (isExiting) setIsExiting(false);
        return null;
    }

    return (
        <div className={styles.popupOverlay}>
            <div className={`${styles.popupCard} ${isExiting ? styles.exiting : ''}`}>
                <div className={styles.content}>
                    <i className="bi bi-exclamation-triangle-fill" style={{ color: 'var(--destructive)' }}></i>
                    <span className={styles.message}>
                        {error}
                    </span>
                </div>
                <button className={styles.closeBtn} onClick={handleClose} type="button">
                    <i className="bi bi-x-lg"></i>
                </button>
            </div>
        </div>
    );
}
