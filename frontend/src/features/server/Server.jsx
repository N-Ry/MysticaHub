import {useState} from "react";
import {Link, useSearchParams} from "react-router-dom";
import Page from "../../components/layouts/Page/Page.jsx";
import Card from "../../components/common/Card/Card.jsx";
import ServerControls from "./components/ServerControls/ServerControls.jsx";
import ConsoleViewer from "./components/ConsoleViewer/ConsoleViewer.jsx";
import ChangesPanel from "./components/ChangesPanel/ChangesPanel.jsx";
import OverridePanel from "./components/OverridePanel/OverridePanel.jsx";
import BackupPanel from "./components/BackupPanel/BackupPanel.jsx";
import DatapackPanel from "./components/DatapackPanel/DatapackPanel.jsx";
import FileManager from "./components/FileManager/FileManager.jsx";
import styles from "./Server.module.css";
import {useI18n} from "../../i18n/index.js";

const TABS = [
    {id: "console", icon: "bi-terminal"},
    {id: "world", icon: "bi-globe-asia-australia"},
    {id: "datapacks", icon: "bi-box-seam"},
    {id: "backups", icon: "bi-archive"},
    {id: "files", icon: "bi-folder2"},
];

export default function Server() {
    const {t} = useI18n();
    const [searchParams] = useSearchParams();
    const [serverStatus, setServerStatus] = useState("CHECKING"); // ONLINE, OFFLINE, STARTING, STOPPING, CHECKING
    const [operation, setOperation] = useState("NONE"); // ワールドを扱う処理（BACKUP, MERGE など）。無ければ NONE

    // 再読み込みや共有で同じ画面を開けるよう、タブは URL に持つ
    const requestedTab = searchParams.get("tab");
    const activeTab = TABS.some(({id}) => id === requestedTab) ? requestedTab : TABS[0].id;

    const server = {status: serverStatus, operation};
    const task = {...server, onOperationChange: setOperation};

    return (
        <Page
            title={t("server.title")}
            heading={t("server.heading")}
            subtitle={t("server.subtitle")}
        >
            <Card>
                <ServerControls {...task} onStatusChange={setServerStatus}/>
            </Card>

            <nav className={styles.tabs} aria-label={t("server.tabs.label")}>
                {TABS.map(({id, icon}) => (
                    <Link
                        key={id}
                        to={`?tab=${id}`}
                        replace
                        className={styles.tab}
                        aria-current={activeTab === id ? "page" : undefined}
                    >
                        <i className={`bi ${icon}`}></i> {t(`server.tabs.${id}`)}
                    </Link>
                ))}
            </nav>

            {/* ログや処理の結果の通知を途切れさせないよう、開いていないタブも隠すだけにする */}
            <section hidden={activeTab !== "console"}>
                <Card title={t("server.console")} mutedHeader padded={false} className={styles.tall}>
                    <ConsoleViewer status={serverStatus} isVisible={activeTab === "console"}/>
                </Card>
            </section>
            <section hidden={activeTab !== "world"}>
                <div className={styles.panels}>
                    <ChangesPanel {...task}/>
                    <OverridePanel {...task}/>
                </div>
            </section>
            <section hidden={activeTab !== "datapacks"}>
                <DatapackPanel {...server}/>
            </section>
            <section hidden={activeTab !== "backups"}>
                <BackupPanel {...task}/>
            </section>
            <section hidden={activeTab !== "files"}>
                <Card
                    title={t("server.fileManager")}
                    mutedHeader
                    className={styles.tall}
                    bodyClassName={styles.fileManagerBody}
                >
                    <FileManager/>
                </Card>
            </section>
        </Page>
    );
}
