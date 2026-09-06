import { NavLink } from "react-router-dom";

import StorageIndicator from "./components/StorageIndicator/StorageIndicator.jsx";
import Logo from "./components/Logo/Logo.jsx";

import styles from "./Sidebar.module.css";
import CollapseButton from "./components/CollapseButton/CollapseButton.jsx";


export default function Sidebar({onMenuClick, isCollapsed, onMouseEnter, onMouseLeave}) {
    return (
        <div onMouseEnter={onMouseEnter} onMouseLeave={onMouseLeave}>
            <aside className={`${styles.sidebar} ${isCollapsed ? styles.collapsed : ""}`}>

                {/* Logo */}
                <Logo isCollapsed={isCollapsed}/>

                {/* Navigation */}
                <nav className={`${styles.nav}`}>
                    <NavLink
                        to="/dashboard"
                        className={({isActive}) =>
                            `${styles.link}
                        ${isActive ? styles.active : ""}`}
                    >
                        <i className="bi bi-grid"></i>
                        <span className={`${styles.text}`}>
                    Dashboard
                </span>
                    </NavLink>

                    <NavLink
                        to="/files"
                        className={({isActive}) =>
                            `${styles.link}
                        ${isActive ? styles.active : ""}`}
                    >
                        <i className="bi bi-folder"></i>
                        <span className={`${styles.text}`}>
                    Files
                </span>
                    </NavLink>

                    <NavLink
                        to="/files/favorite"
                        className={({isActive}) =>
                            `${styles.link}
                        ${isActive ? styles.active : ""}`}
                    >
                        <i className="bi bi-star"></i>
                        <span className={`${styles.text}`}>
                        Favorites
                    </span>
                    </NavLink>

                    <div className={styles.divider}></div>

                    <div className={`${styles.label} ${styles.text}`}>
                        FEATURES
                    </div>

                    <NavLink
                        to="/server"
                        className={({isActive}) =>
                            `${styles.link}
                        ${isActive ? styles.active : ""}`}
                    >
                        <i className="bi bi-hdd-stack"></i>
                        <span className={`${styles.text}`}>
                        Server
                    </span>
                    </NavLink>

                    <NavLink
                        to="/#"
                        className={({isActive}) =>
                            `${styles.link}
                        ${isActive ? styles.active : ""}`}
                    >
                        <i className="bi bi-database"></i>
                        <span className={`${styles.text}`}>
                        Database
                    </span>
                    </NavLink>

                    <div className={styles.divider}></div>

                    <div className={`${styles.label} ${styles.text}`}>
                        SYSTEM
                    </div>

                    <NavLink
                        to="/users"
                        className={({isActive}) =>
                            `${styles.link}
                        ${isActive ? styles.active : ""}`}
                    >
                        <i className="bi bi-grid"></i>
                        <span className={`${styles.text}`}>
                    Management Users
                </span>
                    </NavLink>

                    <NavLink
                        to="/settings"
                        className={({isActive}) =>
                            `${styles.link}
                        ${isActive ? styles.active : ""}`}
                    >
                        <i className="bi bi-gear"></i>
                        <span className={`${styles.text}`}>
                    Settings
                </span>
                    </NavLink>

                </nav>

                {/* Storage */}
                <StorageIndicator
                    isCollapsed={isCollapsed}
                />

                {/* Collapse */}
                <CollapseButton
                    isCollapsed={isCollapsed}
                    onMenuClick={onMenuClick}
                />
            </aside>
        </div>
    );
}
