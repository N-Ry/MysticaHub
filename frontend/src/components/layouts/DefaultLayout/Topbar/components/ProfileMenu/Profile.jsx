import { useEffect, useRef, useState } from "react";
import {useAuth} from "../../../../../../context/AuthContext.jsx";
import {Link, NavLink, useNavigate} from "react-router-dom";

import Avatar from "../../../../../common/User/Avatar/Avatar.jsx";
import styles from "./Profile.module.css"
import {useI18n} from "../../../../../../i18n/index.js";

export default function Profile() {
    const {t} = useI18n();
    const { user, logout } = useAuth();
    const navigate = useNavigate();

    const [isOpen, setIsOpen] = useState(false);
    const dropdownRef = useRef(null);

    // 外側をクリックしたら閉じる
    useEffect(() => {
        function handleClickOutside(event) {
            if (
                dropdownRef.current &&
                !dropdownRef.current.contains(event.target)
            ) {
                setIsOpen(false);
            }
        }

        document.addEventListener("mousedown", handleClickOutside);

        return () => {
            document.removeEventListener("mousedown", handleClickOutside);
        };
    }, []);

    function toggleProfileMenu() {
        setIsOpen(prev => !prev);
    }

    async function handleLogout() {
        setIsOpen(false);
        try {
            await logout();
            navigate("/login", {replace: true});
        } catch (error) {
            console.error(
                "Logout failed:", error
            );
        }
    }

    return (
        <div className={styles.dropdown} ref={dropdownRef}>
            <button type="button"
                    className={styles.profile}
                    onClick={toggleProfileMenu}
                    aria-expanded={isOpen}>

                <Avatar url={user?.avatarUrl} className={styles.avatar}>
                    {user?.displayName?.charAt(0) ?? "U"}
                </Avatar>

                <div className={styles.info}>
                    <span className={styles.name}>
                        {user?.displayName ?? "User"}
                    </span>
                    <span className={styles.role}>
                        {user?.role ?? "Guest"}
                    </span>
                </div>

                <i className={`bi ${isOpen ? "bi-chevron-up" : "bi-chevron-down"}`}></i>
            </button>

            {/* dropdown */}
            {isOpen && (
                <div className={styles.menu}>
                    <Link
                        to={`/users/${user?.username}`}
                        className={styles.menuHeader}
                        onClick={toggleProfileMenu}
                    >
                        <Avatar url={user?.avatarUrl} className={styles.avatarLarge}>
                            {user?.displayName?.charAt(0) ?? "U"}
                        </Avatar>

                        <div>
                            <div className={styles.menuName}>
                                {user?.displayName ?? "User"}
                            </div>

                            <div className={styles.menuEmail}>
                                {user?.address ?? t("username.notCreated")}
                            </div>
                        </div>
                    </Link>

                    <div className={styles.menuDivider} />

                    <NavLink
                        to={`/users/${user?.username}`}
                        className={styles.menuItem}
                        onClick={toggleProfileMenu}
                    >
                        <i className="bi bi-person"></i>
                        <span>
                            {t("topbar.profile")}
                        </span>
                    </NavLink>

                    <NavLink
                        to="/settings"
                        className={styles.menuItem}
                        onClick={toggleProfileMenu}
                    >
                        <i className="bi bi-gear"></i>
                        <span>
                            {t("nav.settings")}
                        </span>
                    </NavLink>

                    <div className={styles.menuDivider} />

                    <button type="button"
                        className={styles.logout}
                        onClick={handleLogout}>

                        <i className="bi bi-box-arrow-right"></i>
                        <span>{t("topbar.logout")}</span>
                    </button>
                </div>
            )}
        </div>
    )
}
