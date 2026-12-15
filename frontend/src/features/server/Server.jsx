import {useState} from "react";
import Page from "../../components/layouts/Page/Page.jsx";
import Card from "../../components/common/Card/Card.jsx";
import ServerControls from "./components/ServerControls/ServerControls.jsx";
import ConsoleViewer from "./components/ConsoleViewer/ConsoleViewer.jsx";
import ChangesPanel from "./components/ChangesPanel/ChangesPanel.jsx";
import OverridePanel from "./components/OverridePanel/OverridePanel.jsx";
import BackupPanel from "./components/BackupPanel/BackupPanel.jsx";
import FileManager from "./components/FileManager/FileManager.jsx";
import styles from "./Server.module.css";
import {useI18n} from "../../i18n/index.js";

export default function Server() {
    const {t} = useI18n();
    const [serverStatus, setServerStatus] = useState("CHECKING"); // ONLINE, OFFLINE, STARTING, STOPPING, CHECKING
    const [operation, setOperation] = useState("NONE"); // ワールドを扱う処理（BACKUP, MERGE など）。無ければ NONE

    return (
        <Page
            title={t("server.title")}
            heading={t("server.heading")}
            subtitle={t("server.subtitle")}
        >
            <div className={styles.grid}>
                {/* Left: Controls + Console */}
                <div className={styles.leftColumn}>
                    <Card>
                        <ServerControls
                            status={serverStatus}
                            onStatusChange={setServerStatus}
                            operation={operation}
                            onOperationChange={setOperation}
                        />
                    </Card>

                    <Card title={t("server.console")} mutedHeader padded={false} className={styles.console}>
                        <ConsoleViewer status={serverStatus}/>
                    </Card>
                </div>

                {/* Right: File Manager */}
                <Card
                    title={t("server.fileManager")}
                    mutedHeader
                    fill
                    className={styles.fileManager}
                    bodyClassName={styles.fileManagerBody}
                >
                    <FileManager/>
                </Card>
            </div>

            <div className={styles.worldPanels}>
                <ChangesPanel
                    status={serverStatus}
                    operation={operation}
                    onOperationChange={setOperation}
                />
                <OverridePanel
                    status={serverStatus}
                    operation={operation}
                    onOperationChange={setOperation}
                />
                <BackupPanel
                    status={serverStatus}
                    operation={operation}
                    onOperationChange={setOperation}
                />
            </div>
        </Page>
    );
}
