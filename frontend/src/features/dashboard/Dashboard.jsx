import {useEffect, useState} from "react";
import {useNavigate} from "react-router-dom";

import Page from "../../components/layouts/Page/Page.jsx";
import {Button} from "../../components/common/Buttons/Buttons.jsx";
import {useAuth} from "../../context/AuthContext.jsx";
import {useError} from "../../context/ErrorContext.jsx";
import {getDashboard} from "../../api/dashboardApi.js";
import {getFriendlyErrorMessage} from "../../utils/errorHandler.js";

import Activity from "./components/Activity/Activity.jsx";
import BackupCard from "./components/BackupCard/BackupCard.jsx";
import RecentFiles from "./components/RecentFiles/RecentFiles.jsx";
import ServerCard from "./components/ServerCard/ServerCard.jsx";
import TaskList from "./components/TaskList/TaskList.jsx";
import {useServerState} from "./useServerState.js";
import styles from "./Dashboard.module.css";
import {useI18n} from "../../i18n/index.js";

const EMPTY_DASHBOARD = {loginMessage: null, tasks: [], projectTasks: [], canOperateServer: false};

export default function Dashboard() {
    const {t} = useI18n();
    const {user} = useAuth();
    const {showError} = useError();
    const navigate = useNavigate();
    const [dashboard, setDashboard] = useState(null);
    const [server, updateServer] = useServerState();

    // 一部が取得できなくてもほかを表示できるよう、残りは各カードが自分で取得する
    useEffect(() => {
        let ignore = false;

        getDashboard()
            .then((data) => {
                if (!ignore) setDashboard(data);
            })
            .catch((error) => {
                if (ignore) return;
                setDashboard(EMPTY_DASHBOARD);
                showError(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [showError]);

    const {loginMessage, tasks, projectTasks, canOperateServer} = dashboard ?? EMPTY_DASHBOARD;

    return (
        <Page
            title={t("dashboard.title")}
            heading={t("dashboard.welcome", {name: user.displayName})}
            subtitle={dashboard ? loginMessage : t("common.loading")}
            actions={
                <Button onClick={() => navigate("/files")}>
                    <i className="bi bi-cloud-arrow-up"></i>
                    {t("common.upload")}
                </Button>
            }
        >
            <div className={styles.content}>
                <TaskList tasks={tasks} projectTasks={projectTasks}/>

                <Activity/>

                <div className={styles.grid}>
                    <div className={styles.column}>
                        <ServerCard server={server} canOperate={canOperateServer} onServerChange={updateServer}/>
                        <BackupCard server={server} onServerChange={updateServer}/>
                    </div>
                    <RecentFiles/>
                </div>
            </div>
        </Page>
    );
}
