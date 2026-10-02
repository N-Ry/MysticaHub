import { useState, useEffect, useRef } from 'react';
import styles from './ConsoleViewer.module.css';
import { sendCommand, fetchServerLogs } from "../../../../api/serverApi.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";

export default function ConsoleViewer({ status }) {
    const {showSuccess} = useSuccess();
    const {showError} = useError();
    const [logs, setLogs] = useState([]);
    const [command, setCommand] = useState('');
    const [isConnected, setIsConnected] = useState(false); // 接続状態の管理
    const wsRef = useRef(null);
    const logEndRef = useRef(null);

    const connectWebSocket = () => {
        if (wsRef.current) {
            wsRef.current.close();
        }

        const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
        const ws = new WebSocket(
            `${protocol}//${window.location.host}/ws/minecraft/console`
        );
        wsRef.current = ws;

        ws.onopen = () => {
            setIsConnected(true);
            showSuccess("コンソールに接続されました")
            setLogs(prev => [...prev, "[System] 🟢 コンソールに接続しました。"]);
        };

        ws.onmessage = (event) => {
            setLogs(prev => {
                const newLogs = [...prev, event.data];
                if (newLogs.length > 1000) return newLogs.slice(newLogs.length - 1000);
                return newLogs;
            });
        };

        ws.onclose = () => {
            setIsConnected(false);
            setLogs(prev => [...prev, "[System] 🔴 切断されました。"]);
        };

        ws.onerror = () => {
            setIsConnected(false);
            ws.close();
        };
    };

    const handleSendCommand = async (e) => {
        e.preventDefault();
        const cmd = command.trim();
        if (!cmd) return;

        setLogs(prev => [...prev, `> ${cmd}`]);
        setCommand('');

        try {
            await sendCommand(cmd);
        } catch (error) {
            setLogs(prev => [...prev, `[Error] Failed to send command: ${error.message}`]);
        }
    };

    useEffect(() => {
        let isUnmounted = false;

        const initConsole = async () => {
            try {
                const historyLogs = await fetchServerLogs();
                if (!isUnmounted && Array.isArray(historyLogs)) {
                    setLogs(historyLogs);
                }
            } catch (error) {
                showError(getFriendlyErrorMessage(error));
                if (!isUnmounted) {
                    setLogs(prev => [...prev, "[System] ⚠️ 過去ログの取得に失敗しました。"]);
                }
            }

            if (!isUnmounted) {
                connectWebSocket();
            }
        };

        initConsole();

        return () => {
            isUnmounted = true;
            if (wsRef.current) {
                wsRef.current.onclose = null;
                wsRef.current.close();
            }
        };
    }, []);

    useEffect(() => {
        if (logEndRef.current) {
            logEndRef.current.scrollIntoView({ behavior: "instant" });
        }
    }, [logs]);

    return (
        <div className={styles.consoleContainer}>
            {/* Header */}
            <div className={styles.consoleHeader}>
                <span className={isConnected ? styles.connectedText : styles.disconnectedText}>
                    {isConnected ? '● Connected' : '○ Disconnected'}
                </span>
                {!isConnected && (
                    <button className={styles.reconnectBtn} onClick={connectWebSocket} type="button">
                        再接続
                    </button>
                )}
            </div>

            {/* Log */}
            <div className={styles.logArea}>
                {logs.map((log, index) => (
                    <div key={index} className={styles.logLine}>
                        {log}
                    </div>
                ))}
                <div ref={logEndRef} />
            </div>

            {/* Command Line */}
            <form className={styles.inputArea} onSubmit={handleSendCommand}>
                <span className={styles.prompt}>&gt;</span>
                <input
                    type="text"
                    className={styles.commandInput}
                    placeholder="Enter command..."
                    value={command}
                    onChange={(e) => setCommand(e.target.value)}
                    disabled={status !== 'ONLINE'}
                />
                <button
                    type="submit"
                    className={styles.sendBtn}
                    disabled={status !== 'ONLINE' || !command.trim()}
                >
                    Send
                </button>
            </form>
        </div>
    );
}
