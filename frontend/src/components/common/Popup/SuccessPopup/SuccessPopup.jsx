import { useEffect, useState } from 'react';
import { useSuccess } from '../../../../context/SuccessContext';
import styles from './SuccessPopup.module.css';

export default function SuccessPopup() {
    const { successMessage, hideSuccess } = useSuccess();
    const [isExiting, setIsExiting] = useState(false);

    const handleClose = () => {
        setIsExiting(true);
        setTimeout(() => {
            hideSuccess();
            setIsExiting(false);
        }, 300);
    };

    useEffect(() => {
        if (!successMessage) return;

        // 3.5秒後に終了アニメーションを開始
        const timer = setTimeout(() => {
            handleClose();
        }, 3500);

        return () => clearTimeout(timer);
    }, [successMessage]);


    if (!successMessage) {
        if (isExiting) setIsExiting(false);
        return null;
    }

    return (
        <div className={styles.popupOverlay}>
            <div className={`${styles.popupCard} ${isExiting ? styles.exiting : ''}`}>
                <div className={styles.content}>
                    <i className="bi bi-check-circle-fill" style={{ color: 'var(--primary, #198754)' }}></i>
                    <span className={styles.message}>{successMessage}</span>
                </div>
                <button className={styles.closeBtn} onClick={handleClose} type="button">
                    <i className="bi bi-x-lg"></i>
                </button>
            </div>
        </div>
    );
}
