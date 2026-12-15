import styles from "./Topbar.module.css"

import Profile from "./components/ProfileMenu/Profile.jsx";
import Notification from "./components/Notification/Notification.jsx";
import ThemeToggle from "./components/ThemeToggle/ThemeToggle.jsx";
import SearchBox from "./components/SearchBox/SearchBox.jsx";

export default function Topbar() {
    return (
        <header className={styles.topbar}>
            {/* Search */}
            <SearchBox/>

            {/* Profile */}
            <div className={styles.profile}>
                {/* Theme */}
                <ThemeToggle/>

                {/* Notification */}
                <Notification/>

                {/* Profile */}
                <Profile/>
            </div>
        </header>
    );
}
