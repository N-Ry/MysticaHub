import {Fragment} from "react";
import {NavLink} from "react-router-dom";

import StorageIndicator from "./components/StorageIndicator/StorageIndicator.jsx";
import Logo from "./components/Logo/Logo.jsx";
import CollapseButton from "./components/CollapseButton/CollapseButton.jsx";

import styles from "./Sidebar.module.css";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useI18n} from "../../../../i18n/index.js";

// ナビゲーション定義。labelKey の無いセクションは見出しを表示しない
const NAV_SECTIONS = [
    {
        items: [
            {to: "/dashboard", icon: "bi-grid", labelKey: "nav.dashboard"},
            {to: "/files", icon: "bi-folder", labelKey: "nav.files", end: true},
            {to: "/files/favorite", icon: "bi-star", labelKey: "nav.favorites"},
        ],
    },
    {
        labelKey: "nav.features",
        items: [
            {to: "/projects", icon: "bi-kanban", labelKey: "nav.projects"},
            {to: "/server", icon: "bi-hdd-stack", labelKey: "nav.server"},
            {to: "/#", icon: "bi-database", labelKey: "nav.database"},
        ],
    },
    {
        labelKey: "nav.system",
        items: [
            {to: "/users", icon: "bi-people", labelKey: "nav.users", adminOnly: true, end: true},
            {to: "/settings", icon: "bi-gear", labelKey: "nav.settings"},
        ],
    },
];

export default function Sidebar({onMenuClick, isCollapsed, onMouseEnter, onMouseLeave}) {
    const {t} = useI18n();
    const {user} = useAuth();
    return (
        <div onMouseEnter={onMouseEnter} onMouseLeave={onMouseLeave}>
            <aside className={`${styles.sidebar} ${isCollapsed ? styles.collapsed : ""}`}>

                {/* Logo */}
                <Logo isCollapsed={isCollapsed}/>

                {/* Navigation */}
                <nav className={styles.nav}>
                    {NAV_SECTIONS.map((section, index) => (
                        <Fragment key={section.labelKey ?? index}>
                            {index > 0 && <div className={styles.divider}></div>}

                            {section.labelKey && (
                                <div className={`${styles.label} ${styles.text}`}>
                                    {t(section.labelKey)}
                                </div>
                            )}

                            {section.items.filter((item) => !item.adminOnly || user?.admin).map((item) => (
                                <NavLink
                                    key={item.to}
                                    to={item.to}
                                    end={item.end}
                                    title={isCollapsed ? t(item.labelKey) : undefined}
                                    className={({isActive}) => `${styles.link} ${isActive ? styles.active : ""}`}
                                >
                                    <i className={`bi ${item.icon}`}></i>
                                    <span className={styles.text}>
                                        {t(item.labelKey)}
                                    </span>
                                </NavLink>
                            ))}
                        </Fragment>
                    ))}
                </nav>

                {/* Storage */}
                <StorageIndicator isCollapsed={isCollapsed}/>

                {/* Collapse */}
                <CollapseButton
                    isCollapsed={isCollapsed}
                    onMenuClick={onMenuClick}
                />
            </aside>
        </div>
    );
}
