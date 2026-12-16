import {useEffect, useRef, useState} from "react";
import {Link} from "react-router-dom";
import {
    fetchNotifications,
    fetchUnreadCount,
    markAllNotificationsRead,
    markNotificationRead,
} from "../../../../../../api/notificationApi.js";
import {useAuth} from "../../../../../../context/AuthContext.jsx";
import {useError} from "../../../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../../../utils/errorHandler.js";
import {getNotificationView} from "../../../../../../utils/notification.js";
import styles from "./Notification.module.css"

const POLL_INTERVAL_MS = 60_000;
const MAX_BADGE_COUNT = 99;

export default function Notification() {
    const {t, locale} = useI18n();
    const {user} = useAuth();
    const {showError} = useError();
    const [unreadCount, setUnreadCount] = useState(0);
    const [notifications, setNotifications] = useState(null);
    const [hasFailed, setHasFailed] = useState(false);
    const [isOpen, setIsOpen] = useState(false);
    const containerRef = useRef(null);

    // 開閉のたびにも数え直し、一覧とずれないようにする
    useEffect(() => {
        let ignore = false;

        async function refresh() {
            if (document.hidden) return;
            try {
                const count = await fetchUnreadCount();
                if (!ignore) setUnreadCount(count);
            } catch {
                // 次の確認で取り直せるため、知らせない
            }
        }

        refresh();
        const intervalId = setInterval(refresh, POLL_INTERVAL_MS);
        document.addEventListener("visibilitychange", refresh);

        return () => {
            ignore = true;
            clearInterval(intervalId);
            document.removeEventListener("visibilitychange", refresh);
        };
    }, [isOpen]);

    useEffect(() => {
        if (!isOpen) return;
        let ignore = false;

        fetchNotifications()
            .then((list) => {
                if (ignore) return;
                setNotifications(list);
                setHasFailed(false);
            })
            .catch(() => {
                if (!ignore) setHasFailed(true);
            });

        const handleClickOutside = (event) => {
            if (!containerRef.current?.contains(event.target)) setIsOpen(false);
        };
        const handleKeyDown = (event) => {
            if (event.key === "Escape") setIsOpen(false);
        };
        document.addEventListener("mousedown", handleClickOutside);
        document.addEventListener("keydown", handleKeyDown);

        return () => {
            ignore = true;
            document.removeEventListener("mousedown", handleClickOutside);
            document.removeEventListener("keydown", handleKeyDown);
        };
    }, [isOpen]);

    const handleSelect = async ({id, read}) => {
        setIsOpen(false);
        if (read) return;

        try {
            await markNotificationRead(id);
            setUnreadCount(await fetchUnreadCount());
        } catch {
            // 移動は済んでいる。未読のまま残るだけなので、知らせない
        }
    };

    const handleReadAll = async () => {
        try {
            await markAllNotificationsRead(notifications[0].id);
            setNotifications((list) => list.map((notification) => ({...notification, read: true})));
            setUnreadCount(await fetchUnreadCount());
        } catch (error) {
            showError(getFriendlyErrorMessage(error));
        }
    };

    const items = (notifications ?? []).flatMap((notification) => {
        const view = getNotificationView(notification, user);
        return view ? [{notification, view}] : [];
    });
    const emptyText = hasFailed
        ? t("notifications.loadFailed")
        : t(notifications ? "notifications.empty" : "common.loading");

    return (
        <div className={styles.container} ref={containerRef}>
            <button
                type="button"
                className={styles.button}
                aria-label={unreadCount > 0
                    ? t("notifications.unread", {count: unreadCount})
                    : t("topbar.notifications")}
                aria-expanded={isOpen}
                onClick={() => setIsOpen((open) => !open)}
            >
                <i className="bi bi-bell"></i>
                {unreadCount > 0 && (
                    <span className={styles.badge} aria-hidden="true">
                        {unreadCount > MAX_BADGE_COUNT ? `${MAX_BADGE_COUNT}+` : unreadCount}
                    </span>
                )}
            </button>

            {isOpen && (
                <section className={styles.panel} aria-label={t("topbar.notifications")}>
                    <header className={styles.header}>
                        <h2 className={styles.heading}>{t("topbar.notifications")}</h2>
                        {items.length > 0 && unreadCount > 0 && (
                            <button type="button" className={styles.readAll} onClick={handleReadAll}>
                                {t("notifications.readAll")}
                            </button>
                        )}
                    </header>

                    {items.length === 0 || hasFailed ? (
                        <p className={styles.empty} role="status">{emptyText}</p>
                    ) : (
                        <ul className={styles.list}>
                            {items.map(({notification, view}) => (
                                <li key={notification.id}>
                                    <Link
                                        to={view.to}
                                        className={`${styles.item} ${notification.read ? "" : styles.unread}`}
                                        onClick={() => handleSelect(notification)}
                                    >
                                        <i className={`bi ${view.icon} ${styles.icon} ${styles[view.variant]}`}></i>
                                        <span className={styles.body}>
                                            <span className={styles.message}>
                                                {t(`notifications.types.${notification.type}`, {
                                                    title: notification.title,
                                                    actor: notification.actor ?? t("common.unknown"),
                                                })}
                                            </span>
                                            {view.detail && <span className={styles.detail}>{view.detail}</span>}
                                            <time className={styles.time} dateTime={notification.createdAt}>
                                                {new Date(notification.createdAt).toLocaleString(locale, {
                                                    dateStyle: "medium",
                                                    timeStyle: "short",
                                                })}
                                            </time>
                                        </span>
                                    </Link>
                                </li>
                            ))}
                        </ul>
                    )}
                </section>
            )}
        </div>
    )
}
