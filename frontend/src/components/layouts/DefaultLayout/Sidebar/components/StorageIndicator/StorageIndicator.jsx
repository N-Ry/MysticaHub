import {useEffect, useState} from "react";
import {Link} from "react-router-dom";

import styles from "./StorageIndicator.module.css";
import {fetchDiskUsage} from "../../../../../../api/storageApi.js";
import {useI18n} from "../../../../../../i18n/index.js";
import {formatBytes} from "../../../../../../utils/fileManager.js";

const REFRESH_INTERVAL = 5 * 60 * 1000;
const BACKUPS_PATH = "/server?tab=backups";
const PART_KEYS = ["server", "backups", "changes", "other"];

function getLevel(percent) {
    if (percent >= 90) return "danger";
    if (percent >= 80) return "warning";
    return "normal";
}

/** 用途ごとの幅（全体に対する %）。フォルダが別のディスクにあると合計が使用量を超えるため、使用量に収まるよう縮める */
function getParts({total, used, breakdown}) {
    const known = breakdown.server + breakdown.backups + breakdown.changes;
    const scale = known > used ? used / known : 1;
    const sizes = {
        server: breakdown.server * scale,
        backups: breakdown.backups * scale,
        changes: breakdown.changes * scale,
        other: Math.max(0, used - known),
    };
    return PART_KEYS.map((key) => ({key, size: sizes[key], width: (sizes[key] / total) * 100}));
}

export default function StorageIndicator({isCollapsed}) {
    const {t, locale} = useI18n();
    const [usage, setUsage] = useState(null);
    const [failed, setFailed] = useState(false);

    // サイドバーは画面を移っても残るため、開いている間は定期的に取り直す
    useEffect(() => {
        let ignore = false;

        async function load() {
            try {
                const data = await fetchDiskUsage();
                if (ignore) return;
                setUsage(data);
                setFailed(false);
            } catch {
                if (!ignore) setFailed(true);
            }
        }

        load();
        const timer = setInterval(load, REFRESH_INTERVAL);
        return () => {
            ignore = true;
            clearInterval(timer);
        };
    }, []);

    const hasUsage = usage && usage.total > 0 && !failed;
    const percent = hasUsage ? Math.round((usage.used / usage.total) * 100) : null;
    const level = hasUsage ? getLevel(percent) : "normal";
    const isLow = level !== "normal";
    const parts = hasUsage && usage.breakdown ? getParts(usage) : null;

    const tooltip = [
        `${t("nav.storage")} ${hasUsage ? `${percent}%` : t("nav.storageParts.unavailable")}`,
        isLow && t("nav.storageParts.low"),
        ...(parts ?? []).map(({key, size}) => `${t(`nav.storageParts.${key}`)}: ${formatBytes(size, 1)}`),
        parts && t("nav.storageParts.measuredAt", {
            time: new Date(usage.breakdown.measuredAt).toLocaleTimeString(locale, {hour: "2-digit", minute: "2-digit"}),
        }),
        t("nav.storageParts.open"),
    ].filter(Boolean).join("\n");

    const bar = (
        <div
            className={styles.progress}
            role="progressbar"
            aria-label={t("nav.storage")}
            aria-valuenow={percent ?? undefined}
            aria-valuemin={0}
            aria-valuemax={100}
        >
            {parts
                ? parts.map(({key, width}) => (
                    <div key={key} className={`${styles.part} ${styles[key]}`} style={{width: `${width}%`}}/>
                ))
                : <div className={`${styles.progressBar} ${styles[level]}`} style={{width: `${percent ?? 0}%`}}/>}
        </div>
    );

    const percentage = (
        <span className={`${styles.percentage} ${styles[level]}`}>
            {isLow && <i className="bi bi-exclamation-triangle-fill" aria-hidden="true"></i>}
            {hasUsage ? `${percent}%` : "—"}
            {isLow && <span className={styles.srOnly}>{t("nav.storageParts.low")}</span>}
        </span>
    );

    // 折りたたみ時と展開時でレイアウトを分ける。1 つのレイアウトを幅に合わせて組み替えると、
    // サイドバーの幅アニメーション中に文字が折り返して崩れるため
    if (isCollapsed) {
        return (
            <Link to={BACKUPS_PATH} className={`${styles.storage} ${styles.mini}`} title={tooltip}>
                <i className="bi bi-hdd"></i>
                {percentage}
                {bar}
            </Link>
        );
    }

    return (
        <Link to={BACKUPS_PATH} className={`${styles.storage} ${styles.full}`} title={tooltip}>
            <div className={styles.header}>
                <div className={styles.title}>
                    <i className="bi bi-hdd"></i>
                    <span>{t("nav.storage")}</span>
                </div>
                {percentage}
            </div>

            {bar}

            <div className={styles.info}>
                {hasUsage ? (
                    <>
                        <span>{t("nav.storageUsed", {size: formatBytes(usage.used, 1)})}</span>
                        <span>{formatBytes(usage.total, 0)}</span>
                    </>
                ) : (
                    <span>{failed ? t("nav.storageParts.unavailable") : "—"}</span>
                )}
            </div>
        </Link>
    );
}
