import { useState, useEffect, useRef } from 'react';
import styles from './ConsoleViewer.module.css';
import { sendCommand } from "../../../../api/serverApi.js";

export default function ConsoleViewer({ status }) {
    const [logs, setLogs] = useState([]);
    const [command, setCommand] = useState('');
    const [isConnected, setIsConnected] = useState(false); // 接続状態の管理
    const wsRef = useRef(null);
    const logEndRef = useRef(null);

    const connectWebSocket = () => {
        // すでに接続がある場合は一度閉じる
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

    // 初回マウント時に一度だけWebSocket接続を行う
    useEffect(() => {
        connectWebSocket();

        return () => {
            if (wsRef.current) {
                wsRef.current.onclose = null; // 画面移動時は切断時のログ追加を防ぐ
                wsRef.current.close();
            }
        };
    }, []);

    // ログが更新されたら自動で一番下までスクロールする
    useEffect(() => {
        if (logEndRef.current) {
            logEndRef.current.scrollIntoView({ behavior: "smooth" });
        }
    }, [logs]);

    const handleSendCommand = async (e) => {
        e.preventDefault();
        const cmd = command.trim();
        if (!cmd) return;

        // ユーザーが入力したコマンドを先に画面に表示し、入力欄をクリア
        setLogs(prev => [...prev, `> ${cmd}`]);
        setCommand('');

        try {
            await sendCommand(cmd);
        } catch (error) {
            setLogs(prev => [...prev, `[Error] Failed to send command: ${error.message}`]);
        }
    };

    return (
        <div className={styles.consoleContainer}>
            {/* 接続状態と手動再接続ボタンを表示するヘッダー */}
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

            {/* ログ表示エリア */}
            <div className={styles.logArea}>
                {logs.map((log, index) => (
                    <div key={index} className={styles.logLine}>
                        {log}
                    </div>
                ))}
                <div ref={logEndRef} />
            </div>

            {/* コマンド入力エリア */}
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
