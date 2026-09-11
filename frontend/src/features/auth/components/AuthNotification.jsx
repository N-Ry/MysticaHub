import { useEffect, useState } from 'react';
import styles from './AuthNotification.module.css';

export default function AuthNotification({ message, type = 'error', onClose }) {
    const [isExiting, setIsExiting] = useState(false);
    const isSuccess = type === 'success';

    const handleClose = () => {
        setIsExiting(true);
        setTimeout(() => {
            onClose();
            setIsExiting(false);
        }, 300);
    };

    useEffect(() => {
        if (!message) return;

        // 3.5秒後に退場アニメーションを開始
        const timer = setTimeout(() => {
            handleClose();
        }, 3500);

        return () => clearTimeout(timer);
    }, [message]);

    if (!message) {
        return null;
    }

    return (
        <div className={styles.notificationOverlay}>
            <div className={`${styles.notificationCard} ${isSuccess ? styles.success : styles.error} ${isExiting ? styles.exiting : ''}`}>
                <div className={styles.content}>
                    <span className={styles.icon}>
                        {isSuccess ? '✓' : '⚠️'}
                    </span>
                    <span className={styles.message}>
                        {message}
                    </span>
                </div>
                <button className={styles.closeBtn} onClick={handleClose} type="button">
                    ✕
                </button>
            </div>
        </div>
    );
}
