import {useState} from "react";

import Sidebar from "./Sidebar/Sidebar.jsx";
import Topbar from "./Topbar/Topbar.jsx";

import styles from "./DefaultLayout.module.css";
import {Outlet} from "react-router-dom";
import ErrorPopup from "../../common/Popup/ErrorPopup/ErrorPopup.jsx";
import SuccessPopup from "../../common/Popup/SuccessPopup/SuccessPopup.jsx";

export default function DefaultLayout() {
    const [isCollapsed, setIsCollapsed] = useState(true);

    const toggleSidebar = () => {
        setIsCollapsed(prev => !prev);
    };

    return (
        <div className={styles.layout}>
            <Sidebar
                onMenuClick={toggleSidebar}
                onMouseEnter={() => setIsCollapsed(false)}
                onMouseLeave={() => setIsCollapsed(true)}
                isCollapsed={isCollapsed}
            />

            <div className={styles.main}>
                <Topbar/>

                <ErrorPopup />
                <SuccessPopup />

                <main className={styles.contentBackground}>
                    <div className={styles.content}>
                        <Outlet />
                    </div>
                </main>
            </div>
        </div>
    );
}
