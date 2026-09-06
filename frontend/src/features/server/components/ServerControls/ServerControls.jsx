import {useEffect, useState} from 'react';
import styles from './ServerControls.module.css';
import {fetchServerMetrics, fetchServerStatus, runServer, stopServer} from "../../../../api/serverApi.js";

export default function ServerControls({ status, onStatusChange }) {
    const [loading, setLoading] = useState(false);
    const [metrics, setMetrics] = useState({ cpu: 0, ramUsed: "0.0", ramTotal: "0.0" });

    const isOnline = status === 'ONLINE';
    const isStarting = status === 'STARTING';
    const isOffline = status === 'OFFLINE';

    const checkStatus = async () => {
        try {
            const data = await fetchServerStatus();
            onStatusChange(data.status);
        } catch (e) {
            console.error(e);
        }
    };

    const updateMetrics = async () => {
        try {
            const data = await fetchServerMetrics();
            setMetrics(data);
        } catch (e) {
            console.error(e);
        }
    };

    const handleStart = async () => {
        setLoading(true);
        try {
            await runServer();
            onStatusChange('STARTING');
        } catch (e) {
            alert(e.message);
        } finally {
            setLoading(false);
        }
    };

    const handleStop = async () => {
        setLoading(true);
        try {
            await stopServer();
            onStatusChange('OFFLINE');
        } catch (e) {
            alert(e.message);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        checkStatus();
    }, []);

    useEffect(() => {
        const syncServerState = async () => {
            try {
                const statusData = await fetchServerStatus();
                const currentStatus = statusData?.status || 'OFFLINE';
                onStatusChange(currentStatus);

                if (currentStatus === 'ONLINE') {
                    const metricsData = await fetchServerMetrics();
                    setMetrics(metricsData);
                } else {
                    setMetrics({ cpu: 0, ramUsed: "0.0", ramTotal: "0.0" });
                }
            } catch (error) {
                console.error("ステータスの同期に失敗しました:", error);
                onStatusChange('OFFLINE');
            }
        };

        syncServerState();
        const intervalId = setInterval(syncServerState, 3000);

        return () => clearInterval(intervalId);
    }, [onStatusChange]);

    useEffect(() => {
        let intervalId = null;

        if (isOnline) {
            updateMetrics();
            intervalId = setInterval(updateMetrics, 3000);
        } else {
            // オフラインの時は数値を0にリセット
            setMetrics({ cpu: 0, ramUsed: "0.0", ramTotal: "0.0" });
        }

        return () => {
            if (intervalId) clearInterval(intervalId);
        };
    }, [isOnline]);

    return (
        <div className={styles.controlsContainer}>
            {/* Infos */}
            <div className={styles.infoRow}>
                <div className={styles.statusBox}>
                    <span className={styles.label}>Status:</span>
                    <span className={`
                        ${styles.statusBadge} 
                        ${isOnline ? styles.online : isStarting ? styles.starting : styles.offline}`
                    }>
                        {isOnline ? ' ONLINE' : isStarting ? ' STARTING...' : ' OFFLINE'}
                    </span>
                </div>
                <div className={styles.resourceBox}>
                    <span className={styles.label}>
                        CPU:
                    </span>
                    <span className={styles.value}>
                        {metrics.cpu}%
                    </span>
                </div>
                <div className={styles.resourceBox}>
                    <span className={styles.label}>
                        RAM:
                    </span>
                    <span className={styles.value}>
                        {metrics.ramUsed} GB / {metrics.ramTotal} GB
                    </span>
                </div>
            </div>

            {/* Action Buttons */}
            <div className={styles.actionRow}>
                <button
                    className={`${styles.btn} ${styles.btnStart}`}
                    disabled={!isOffline}
                    onClick={handleStart}
                >
                    <i className="bi bi-play-fill"></i>
                    {isStarting ? 'Starting...' : 'Start'}
                </button>
                <button
                    className={`${styles.btn} ${styles.btnStop}`}
                    disabled={isOffline}
                    onClick={handleStop}
                >
                    <i className="bi bi-stop-fill"></i>
                    Stop
                </button>
                <button
                    className={`${styles.btn} ${styles.btnRestart}`}
                    disabled={!isOnline}
                >
                    <i className="bi bi-arrow-clockwise"></i>
                    Restart
                </button>
                <button
                    className={`${styles.btn} ${styles.btnReload}`}
                    disabled={!isOnline}
                >
                    <i className="bi bi-arrow-repeat"></i>
                    Reload
                </button>
            </div>
        </div>
    );
}
