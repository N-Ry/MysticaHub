import {useState} from "react";
import {Link, useSearchParams} from "react-router-dom";
import Page from "../../components/layouts/Page/Page.jsx";
import {Button} from "../../components/common/Buttons/Buttons.jsx";
import Card from "../../components/common/Card/Card.jsx";
import ServerControls from "./components/ServerControls/ServerControls.jsx";
import ConsoleViewer from "./components/ConsoleViewer/ConsoleViewer.jsx";
import WorldDownloadPanel from "./components/WorldDownloadPanel/WorldDownloadPanel.jsx";
import ChangesPanel from "./components/ChangesPanel/ChangesPanel.jsx";
import OverridePanel from "./components/OverridePanel/OverridePanel.jsx";
import BackupPanel from "./components/BackupPanel/BackupPanel.jsx";
import DatapackPanel from "./components/DatapackPanel/DatapackPanel.jsx";
import PluginPanel from "./components/PluginPanel/PluginPanel.jsx";
import VersionPanel from "./components/VersionPanel/VersionPanel.jsx";
import FileManager from "./components/FileManager/FileManager.jsx";
import WorldMapModal from "./components/WorldMapModal/WorldMapModal.jsx";
import styles from "./Server.module.css";
import {useI18n} from "../../i18n/index.js";

const TABS = [
    {id: "world", icon: "bi-globe-asia-australia"},
    {id: "datapacks", icon: "bi-box-seam"},
    {id: "plugins", icon: "bi-plug"},
    {id: "version", icon: "bi-layers"},
    {id: "backups", icon: "bi-archive"},
    {id: "files", icon: "bi-folder2"},
];

export default function Server() {
    const {t} = useI18n();
    const [searchParams] = useSearchParams();
    const [serverStatus, setServerStatus] = useState("CHECKING"); // ONLINE, OFFLINE, STARTING, STOPPING, CHECKING
    const [operation, setOperation] = useState("NONE"); // ワールドを扱う処理（BACKUP, MERGE など）。無ければ NONE
    const [isMapOpen, setIsMapOpen] = useState(false);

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
            actions={
                <Button variant="secondary" onClick={() => setIsMapOpen(true)}>
                    <i className="bi bi-map"></i>
                    {t("server.map.open")}
                </Button>
            }
        >
            <div className={styles.layout}>
                {/* 操作とコンソールは、どのタブを開いていても見えるようにする */}
                <div className={styles.side}>
                    <Card>
                        <ServerControls {...task} onStatusChange={setServerStatus}/>
                    </Card>
                    <Card title={t("server.console")} mutedHeader padded={false} className={styles.console}>
                        <ConsoleViewer status={serverStatus}/>
                    </Card>
                </div>

                <div>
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

                    {/* 処理の結果の通知を途切れさせないよう、開いていないタブも隠すだけにする */}
                    <section hidden={activeTab !== "world"}>
                        <div className={styles.panels}>
                            <WorldDownloadPanel {...task}/>
                            <ChangesPanel {...task}/>
                            <OverridePanel {...task}/>
                        </div>
                    </section>
                    <section hidden={activeTab !== "datapacks"}>
                        <DatapackPanel {...server}/>
                    </section>
                    <section hidden={activeTab !== "plugins"}>
                        <PluginPanel {...server}/>
                    </section>
                    <section hidden={activeTab !== "version"}>
                        <VersionPanel {...task}/>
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
                </div>
            </div>

            {isMapOpen && <WorldMapModal serverStatus={serverStatus} onClose={() => setIsMapOpen(false)}/>}
        </Page>
    );
}
