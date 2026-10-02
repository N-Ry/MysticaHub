import styles from "./Modals.module.css";
import {CloseButton, CancelButton, DangerButton, SubmitButton} from "../Buttons/Buttons.jsx";
import {useEffect} from "react";

export function SuccessModal({children,
                                 title,
                                 isOpen = false,
                                 onAction,
                                 actionButtonText = "Confirm",
}) {
    const handleBackdropClick = (event) => {
        if (event.target === event.currentTarget) {
            onAction();
        }
    };

    useEffect(() => {
        const handleKeyDown = (e) => {
            if (e.key === 'Escape') {
                onAction();
            }
        };

        window.addEventListener('keydown', handleKeyDown);

        return () => {
            window.removeEventListener('keydown', handleKeyDown);
        };
    }, [isOpen, onAction]);

    if (isOpen) {
        return (
            <div className={styles.overlay} onClick={handleBackdropClick}>
                <div className={`${styles.successModalContent} ${styles.successModalLayout}`}>
                    <div className={styles.successModalBody}>
                        <i className={`bi bi-check-circle-fill ${styles.successModalIcon}`}></i>
                        <h3 className={styles.successModalTitle}>
                            {title}
                        </h3>
                        <p className={styles.successModalText}>
                            {children}
                        </p>
                        <SubmitButton onClick={onAction}>
                            {actionButtonText}
                        </SubmitButton>
                    </div>
                </div>
            </div>
        );
    } else {
        return null;
    }
}

export function ConfirmationModal({children,
                                     title,
                                     isOpen = false,
                                     isEnabledConfirmButton = true,
                                     onConfirm,
                                     onCancel,
                                     confirmButtonText = "Confirm",
                                     cancelButtonText = "Cancel"
                                 }) {
    if (isOpen) {
        return (
            <div className={styles.overlay}>
                <div className={styles.content}>
                    <div className={styles.header}>
                        <h4 className={styles.title}>
                            <i className="bi bi-check-circle" style={{ color: '#198754' }}></i>
                            {title}
                        </h4>
                        <CloseButton onClick={onCancel}></CloseButton>
                    </div>
                    <div className={styles.body}>
                        {children}
                    </div>
                    <div className={styles.footer}>
                        <CancelButton onClick={onCancel}>
                            {cancelButtonText}
                        </CancelButton>
                        <SubmitButton onClick={onConfirm} disabled={isEnabledConfirmButton}>
                            {confirmButtonText}
                        </SubmitButton>
                    </div>
                </div>
            </div>
        )
    } else {
        return null;
    }
}

export function ExclamationModal({children,
                                             title,
                                             isOpen = false,
                                             isEnabledConfirmButton = true,
                                             onConfirm,
                                             onCancel,
                                             confirmButtonText = "Delete",
                                             cancelButtonText = "Cancel"
                                         }) {
    if (isOpen) {
        return (
            <div className={styles.overlay}>
                <div className={styles.content}>
                    <div className={styles.header}>
                        <h4 className={styles.title}>
                            <i className="bi bi-exclamation-triangle-fill" style={{ color: '#dc3545' }}></i>
                            {title}
                        </h4>
                        <CloseButton onClick={onCancel}></CloseButton>
                    </div>
                    <div className={styles.body}>
                        {children}
                    </div>
                    <div className={styles.footer}>
                        <CancelButton onClick={onCancel}>
                            {cancelButtonText}
                        </CancelButton>
                        <DangerButton onClick={onConfirm} disabled={isEnabledConfirmButton}>
                            {confirmButtonText}
                        </DangerButton>
                    </div>
                </div>
            </div>
        )
    } else {
        return null;
    }
}
