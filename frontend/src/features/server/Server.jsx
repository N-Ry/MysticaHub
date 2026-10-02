import { useState } from 'react';
import styles from "./Server.module.css";

import ServerControls from './components/ServerControls/ServerControls.jsx';
import ConsoleViewer from './components/ConsoleViewer/ConsoleViewer.jsx';
import FileManager from './components/FileManager/FileManager.jsx';
import Title from "../../components/layouts/Title/Title.jsx";
import {Helmet} from "react-helmet-async";

export default function Server() {
    const [serverStatus, setServerStatus] = useState('CHECKING'); // ONLINE, OFFLINE, STARTING, CHECKING

    return (
        <div className={styles.container}>
            <Helmet>
                <title>Server | MysticaHub</title>
            </Helmet>

            {/* title */}
            <Title subtitle={"Manage and monitor your servers."}>
                Server Management
            </Title>

            {/* メイングリッド */}
            <div className={styles.mainGrid}>

                {/* Left Side : Console*/}
                <div className={styles.leftColumn}>
                    <div className={styles.controlPanel}>
                        <ServerControls
                            status={serverStatus}
                            onStatusChange={setServerStatus}
                        />
                    </div>

                    <div className={styles.consoleSection}>
                        <div className={styles.sectionHeader}>
                            <h3>Server Console</h3>
                        </div>
                        <ConsoleViewer status={serverStatus} />
                    </div>
                </div>

                {/* Right Side : File Manager */}
                <div className={styles.managementSection}>
                    <div className={styles.sectionHeader}>
                        <h3>File Manager</h3>
                    </div>
                    <div className={styles.tabContent}>
                        <FileManager />
                    </div>
                </div>

            </div>
        </div>
    );
}
