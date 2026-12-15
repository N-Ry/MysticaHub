import {useState} from "react";
import {getChangePreviewUrl} from "../../../../api/changeApi.js";
import {useI18n} from "../../../../i18n/index.js";
import styles from "./ChangeCompare.module.css";

// 画像には、範囲の外側も 2 チャンクずつ含まれる（バックエンドの ChangePreview と合わせる）
const MARGIN = 32;

const percent = (value, total) => `${value / total * 100}%`;

/** 変更前後を真上から見た画像。境目を左右に動かして見比べる */
export default function ChangeCompare({change}) {
    const {t} = useI18n();
    const [divider, setDivider] = useState(50); // 左からこの割合までが変更前
    const [isHighlighted, setIsHighlighted] = useState(false);
    const [hasFailed, setHasFailed] = useState(false);

    const width = change.maxX - change.minX + 1 + MARGIN * 2;
    const height = change.maxZ - change.minZ + 1 + MARGIN * 2;

    const renderImage = (name, label, style) => (
        <img src={getChangePreviewUrl(change, name)} alt={label} style={style} onError={() => setHasFailed(true)}/>
    );

    if (hasFailed) return <p className={styles.note}>{t("changes.compare.failed")}</p>;

    return (
        <figure className={styles.compare} style={{"--ratio": width / height}}>
            <div className={styles.view}>
                {renderImage("before", t("changes.compare.before"))}
                {renderImage("after", t("changes.compare.after"), {clipPath: `inset(0 0 0 ${divider}%)`})}
                {isHighlighted && renderImage("changes", t("changes.compare.highlight"))}
                <div
                    className={styles.range}
                    style={{inset: `${percent(MARGIN, height)} ${percent(MARGIN, width)}`}}
                ></div>
                <div className={styles.divider} style={{left: `${divider}%`}}></div>
                {divider > 0 && <span className={styles.before}>{t("changes.compare.before")}</span>}
                {divider < 100 && <span className={styles.after}>{t("changes.compare.after")}</span>}
            </div>
            <input
                type="range"
                className={styles.slider}
                min="0"
                max="100"
                value={divider}
                onChange={(event) => setDivider(Number(event.target.value))}
                aria-label={t("changes.compare.slider")}
            />
            <label className={styles.highlight}>
                <input
                    type="checkbox"
                    checked={isHighlighted}
                    onChange={(event) => setIsHighlighted(event.target.checked)}
                />
                {t("changes.compare.highlight")}
            </label>
            <figcaption className={styles.note}>{t("changes.compare.note")}</figcaption>
        </figure>
    );
}
