import {useEffect, useState} from "react";
import {useNavigate} from "react-router-dom";

import Page from "../../components/layouts/Page/Page.jsx";
import {Button} from "../../components/common/Buttons/Buttons.jsx";
import {useAuth} from "../../context/AuthContext.jsx";
import {useError} from "../../context/ErrorContext.jsx";
import {getDashboard} from "../../api/dashboardApi.js";
import {getFriendlyErrorMessage} from "../../utils/errorHandler.js";

import QuickAccess from "./components/QuickAccess/QuickAccess.jsx";
import RecentFiles from "./components/RecentFiles/RecentFiles.jsx";
import Activity from "./components/Activity/Activity.jsx";
import styles from "./Dashboard.module.css";
import {useI18n} from "../../i18n/index.js";

export default function Dashboard() {
    const {t} = useI18n();
    const {user} = useAuth();
    const {showError} = useError();
    const navigate = useNavigate();
    const [loginMessage, setLoginMessage] = useState(undefined);

    useEffect(() => {
        let ignore = false;

        getDashboard()
            .then((data) => {
                if (!ignore) setLoginMessage(data.loginMessage);
            })
            .catch((error) => {
                if (ignore) return;
                setLoginMessage(null);
                showError(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [showError]);

    return (
        <Page
            title={t("dashboard.title")}
            heading={t("dashboard.welcome", {name: user.displayName})}
            subtitle={loginMessage === undefined ? t("common.loading") : loginMessage}
            actions={
                <Button onClick={() => navigate("/files")}>
                    <i className="bi bi-cloud-arrow-up"></i>
                    {t("common.upload")}
                </Button>
            }
        >
            <div className={styles.content}>
                <QuickAccess/>

                <div className={styles.grid}>
                    <RecentFiles/>
                    <Activity/>
                </div>
            </div>
        </Page>
    );
}
