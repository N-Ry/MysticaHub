import QuickAccess from "./components/QuickAccess";
import RecentFiles from "./components/RecentFiles";
import Activity from "./components/Activity/Activity.jsx";

import { useAuth } from "../../context/AuthContext.jsx";
import { getDashboard } from "../../api/dashboardApi.js";
import {useEffect, useRef, useState} from "react";
import Title from "../../components/layouts/Title/Title.jsx";
import {Helmet} from "react-helmet-async";

function Dashboard() {
    const { user } = useAuth();
    const [loginMessage, setLoginMessage] = useState( "Loading..." );

    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);

    useEffect(() => {
        async function loadDashboard() {
            setLoading(true);
            setError(null);

            try {
                const data = await getDashboard();

                setLoginMessage(data.loginMessage);
            } catch (error) {
                console.error(error);

                setError(
                    "ダッシュボードを取得できませんでした。"
                );
            } finally {
                setLoading(false);
            }
        }

        loadDashboard();

    }, []);


    return (
        <div className="dashboard-page">
            <Helmet>
                <title>Dashboard | MysticaHub</title>
            </Helmet>

            {/* Welcome */}
            <section className="dashboard-header">
                <Title subtitle={loginMessage}>
                    Welcome,
                    <span>{user.username}</span>
                </Title>
                <button className="btn btn-success dashboard-upload-button">
                    <i className="bi bi-cloud-arrow-up me-2"></i>
                    Upload
                </button>
            </section>

            {/* Quick Access */}
            <QuickAccess />

            {/* Main Grid */}
            <div className="dashboard-grid">
                <RecentFiles />
                <Activity />
            </div>
        </div>
    );
}

export default Dashboard;
