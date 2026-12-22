import { useState, useEffect, useRef } from 'react';
import {createPortal} from "react-dom";
import styles from './ConsoleViewer.module.css';
import { sendCommand, fetchServerLogs } from "../../../../api/serverApi.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";

export default function ConsoleViewer({ status }) {
    const {t} = useI18n();
    const {showSuccess} = useSuccess();
    const {showError} = useError();
    const [logs, setLogs] = useState([]);
    const [command, setCommand] = useState('');
    const [isConnected, setIsConnected] = useState(false); // 接続状態の管理
    const [isExpanded, setIsExpanded] = useState(false);
    const wsRef = useRef(null);
    const logAreaRef = useRef(null);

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
            showSuccess(t("console.connectedPopup"))
            setLogs(prev => [...prev, t("console.connectedLog")]);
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
            setLogs(prev => [...prev, t("console.disconnectedLog")]);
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
            setLogs(prev => [...prev, t("console.sendFailed", {message: error.message})]);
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
                    setLogs(prev => [...prev, t("console.historyFailed")]);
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
        // ページ全体は動かさず、ログの中だけを一番下へ送る
        const area = logAreaRef.current;
        if (area) area.scrollTop = area.scrollHeight;
    }, [logs, isExpanded]);

    // 接続とログはこのコンポーネントが持つため、拡大しても表示先が変わるだけで切断されない
    const consoleBody = (
        <div className={styles.consoleContainer}>
            {/* Header */}
            <div className={styles.consoleHeader}>
                <span className={isConnected ? styles.connectedText : styles.disconnectedText}>
                    {isConnected ? t("console.connected") : t("console.disconnected")}
                </span>
                <div className={styles.headerActions}>
                    {!isConnected && (
                        <button className={styles.reconnectBtn} onClick={connectWebSocket} type="button">
                            {t("console.reconnect")}
                        </button>
                    )}
                    {!isExpanded && (
                        <button
                            className={styles.expandBtn}
                            onClick={() => setIsExpanded(true)}
                            type="button"
                            aria-label={t("console.expand")}
                            title={t("console.expand")}
                        >
                            <i className="bi bi-arrows-fullscreen"></i>
                        </button>
                    )}
                </div>
            </div>

            {/* Log */}
            <div className={styles.logArea} ref={logAreaRef}>
                {logs.map((log, index) => (
                    <div key={index} className={styles.logLine}>
                        {log}
                    </div>
                ))}
            </div>

            {/* Command Line */}
            <form className={styles.inputArea} onSubmit={handleSendCommand}>
                <span className={styles.prompt}>&gt;</span>
                <input
                    type="text"
                    className={styles.commandInput}
                    placeholder={t("console.placeholder")}
                    value={command}
                    onChange={(e) => setCommand(e.target.value)}
                    disabled={status !== 'ONLINE'}
                />
                <button
                    type="submit"
                    className={styles.sendBtn}
                    disabled={status !== 'ONLINE' || !command.trim()}
                >
                    {t("console.send")}
                </button>
            </form>
        </div>
    );

    if (!isExpanded) return consoleBody;

    return (
        <>
            <div className={styles.expandedPlaceholder}>
                <span>{t("console.expanded")}</span>
                <button className={styles.reconnectBtn} onClick={() => setIsExpanded(false)} type="button">
                    {t("console.collapse")}
                </button>
            </div>
            {/* 置き場所の列は sticky で重なりの基準になり、手前に出られないため body 直下に出す */}
            {createPortal(<Modal
                isOpen
                size="full"
                padded={false}
                title={t("server.console")}
                icon="bi-terminal"
                onClose={() => setIsExpanded(false)}
            >
                {consoleBody}
            </Modal>, document.body)}
        </>
    );
}
