import {useEffect, useRef} from "react";
import styles from "./Modals.module.css";
import {Button, CloseButton} from "../Buttons/Buttons.jsx";
import {useI18n} from "../../../i18n/index.js";

const SIZE_CLASS = {
    sm: styles.sm,
    md: styles.md,
    lg: styles.lg,
    full: styles.full,
};

const TONE_CLASS = {
    success: styles.iconSuccess,
    danger: styles.iconDanger,
};

/**
 * モーダル表示中のみ Escape キーで handler を呼ぶ。返した ref は role="dialog" の要素に付ける。
 * モーダルが重なっているときは、一番手前だけを閉じる
 */
function useEscapeKey(isActive, handler) {
    const dialogRef = useRef(null);

    useEffect(() => {
        if (!isActive || !handler) return;

        const handleKeyDown = (event) => {
            if (event.key !== "Escape") return;
            if ([...document.querySelectorAll('[role="dialog"]')].at(-1) !== dialogRef.current) return;

            event.stopImmediatePropagation(); // 手前が閉じた直後に、奥のモーダルまで閉じないようにする
            handler();
        };

        window.addEventListener("keydown", handleKeyDown);
        return () => window.removeEventListener("keydown", handleKeyDown);
    }, [isActive, handler]);

    return dialogRef;
}

/**
 * モーダルの共通枞（オーバーレイ + ヘッダー + 本文 + フッター）。
 * - size: sm / md / lg / full（画面いっぱい。中身は本文の高さに合わせて広げる）
 * - tone: タイトルアイコンの色（success / danger）
 * - padded=false で本文の余白を無くす（エディタ等用）
 * - closeOnEscape=false で Escape キーでのクローズを無効化（編集中の内容を失わないため）
 */
export function Modal({
                          children,
                          title,
                          icon,
                          tone,
                          isOpen = false,
                          onClose,
                          footer,
                          size = "md",
                          padded = true,
                          closeOnEscape = true,
                      }) {
    const dialogRef = useEscapeKey(isOpen && closeOnEscape, onClose);

    if (!isOpen) return null;

    return (
        <div className={styles.overlay}>
            <div ref={dialogRef} className={`${styles.content} ${SIZE_CLASS[size] ?? styles.md}`} role="dialog" aria-modal="true">
                <div className={styles.header}>
                    <h4 className={styles.title}>
                        {icon && <i className={`bi ${icon} ${TONE_CLASS[tone] ?? ""}`}></i>}
                        {title}
                    </h4>
                    {onClose && <CloseButton onClick={onClose}/>}
                </div>
                <div className={`${styles.body} ${padded ? styles.padded : ""}`}>
                    {children}
                </div>
                {footer && (
                    <div className={styles.footer}>
                        {footer}
                    </div>
                )}
            </div>
        </div>
    );
}

export function SuccessModal({
                                 children,
                                 title,
                                 isOpen = false,
                                 onAction,
                                 actionButtonText,
                             }) {
    const {t} = useI18n();
    const dialogRef = useEscapeKey(isOpen, onAction);

    if (!isOpen) return null;

    const handleBackdropClick = (event) => {
        if (event.target === event.currentTarget) {
            onAction();
        }
    };

    return (
        <div className={styles.overlay} onClick={handleBackdropClick}>
            <div ref={dialogRef} className={`${styles.content} ${styles.sm} ${styles.success}`} role="dialog" aria-modal="true">
                <i className={`bi bi-check-circle-fill ${styles.successIcon}`}></i>
                <h3 className={styles.successTitle}>
                    {title}
                </h3>
                <div className={styles.successText}>
                    {children}
                </div>
                <Button className={styles.successAction} onClick={onAction}>
                    {actionButtonText ?? t("common.confirm")}
                </Button>
            </div>
        </div>
    );
}

export function ConfirmationModal({
                                      children,
                                      title,
                                      isOpen = false,
                                      confirmDisabled = false,
                                      onConfirm,
                                      onCancel,
                                      confirmButtonText,
                                      cancelButtonText,
                                      size = "md",
                                  }) {
    const {t} = useI18n();
    return (
        <Modal
            isOpen={isOpen}
            title={title}
            icon="bi-check-circle"
            tone="success"
            size={size}
            onClose={onCancel}
            footer={
                <>
                    <Button variant="secondary" onClick={onCancel}>
                        {cancelButtonText ?? t("common.cancel")}
                    </Button>
                    <Button onClick={onConfirm} disabled={confirmDisabled}>
                        {confirmButtonText ?? t("common.confirm")}
                    </Button>
                </>
            }
        >
            {children}
        </Modal>
    );
}

export function ExclamationModal({
                                     children,
                                     title,
                                     isOpen = false,
                                     confirmDisabled = false,
                                     onConfirm,
                                     onCancel,
                                     confirmButtonText,
                                     cancelButtonText,
                                     size = "md",
                                 }) {
    const {t} = useI18n();
    return (
        <Modal
            isOpen={isOpen}
            title={title}
            icon="bi-exclamation-triangle-fill"
            tone="danger"
            size={size}
            onClose={onCancel}
            footer={
                <>
                    <Button variant="secondary" onClick={onCancel}>
                        {cancelButtonText ?? t("common.cancel")}
                    </Button>
                    <Button variant="danger" onClick={onConfirm} disabled={confirmDisabled}>
                        {confirmButtonText ?? t("common.delete")}
                    </Button>
                </>
            }
        >
            {children}
        </Modal>
    );
}
