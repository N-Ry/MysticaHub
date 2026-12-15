import {useState} from "react";
import {
    clearUpload,
    getSnapshotUrl,
    startSnapshot,
    submitChange,
    uploadChangeImage,
    uploadRegion,
} from "../../../../api/changeApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import {isOtherWorkspace, pickRegionFiles} from "../../../../utils/worldChange.js";
import styles from "./ChangesPanel.module.css";

const MAX_IMAGES = 5;

/** 申請する人の作業: 書き出し → 手元で建築 → 送信 */
export default function ChangeWorkspace({change, isBusy, run, onUploadingChange}) {
    const {t, locale} = useI18n();
    const {showError} = useError();
    const [regions, setRegions] = useState([]);
    const [images, setImages] = useState([]);
    const [comment, setComment] = useState(change.comment ?? "");
    const [progress, setProgress] = useState(null); // {sent, total}
    const folder = `mystica-${change.id}`;

    const handleFolder = ({target}) => {
        const files = Array.from(target.files);
        target.value = ""; // 同じフォルダを選び直せるようにする
        if (files.length === 0) return;

        const picked = isOtherWorkspace(files, change) ? [] : pickRegionFiles(files, change);
        // 範囲の地形が無ければ、違うフォルダを選んでいる
        if (!picked.some(({kind}) => kind === "region")) {
            showError(t("changes.wrongFolder", {folder}));
            return;
        }
        setRegions(picked);
    };

    const handleSubmit = async () => {
        const total = regions.length + images.length;
        let sent = 0;
        const advance = () => setProgress({sent: ++sent, total});

        setProgress({sent, total});
        onUploadingChange(true);
        await run(async () => {
            await clearUpload(change.id);
            for (const region of regions) {
                await uploadRegion(change.id, region);
                advance();
            }
            for (const image of images) {
                await uploadChangeImage(change.id, image);
                advance();
            }
            await submitChange(change.id, comment);
        }, "CHECK");
        setProgress(null);
        onUploadingChange(false);
    };

    const isLocked = isBusy || progress !== null;
    const totalSize = regions.reduce((sum, {file}) => sum + file.size, 0);

    return (
        <ol className={styles.steps}>
            <li>
                <h5>{t("changes.steps.download")}</h5>
                <p className={styles.note}>{t("changes.steps.downloadNote")}</p>
                <div className={styles.tools}>
                    <Button
                        variant={change.snapshotAt ? "secondary" : "primary"}
                        size="sm"
                        disabled={isLocked}
                        onClick={() => run(() => startSnapshot(change.id), "SNAPSHOT")}
                    >
                        {change.snapshotAt ? t("changes.snapshotAgain") : t("changes.snapshot")}
                    </Button>
                    {change.snapshotAt && (
                        <a className={styles.link} href={getSnapshotUrl(change.id)} download>
                            <i className="bi bi-download"></i>{" "}
                            {t("changes.downloadWorld", {
                                date: new Date(change.snapshotAt).toLocaleString(locale, {
                                    dateStyle: "short",
                                    timeStyle: "short",
                                }),
                            })}
                        </a>
                    )}
                </div>
                {change.snapshotAt && <p className={styles.note}>{t("changes.snapshotAgainNote")}</p>}
            </li>
            <li>
                <h5>{t("changes.steps.build")}</h5>
                <p className={styles.note}>{t("changes.steps.buildNote", {folder})}</p>
            </li>
            <li>
                <h5>{t("changes.steps.submit")}</h5>
                <p className={styles.note}>{t("changes.steps.submitNote", {folder})}</p>
                <div className={styles.form}>
                    <div className={styles.tools}>
                        <label className={styles.picker}>
                            <input
                                type="file"
                                webkitdirectory="true"
                                onChange={handleFolder}
                                disabled={isLocked || !change.snapshotAt}
                            />
                            <i className="bi bi-folder2-open"></i> {t("changes.chooseFolder")}
                        </label>
                        {regions.length > 0 && (
                            <span className={styles.note}>
                                {t("changes.folderSelected", {count: regions.length, size: formatBytes(totalSize, 1)})}
                            </span>
                        )}
                    </div>
                    <label className={styles.field}>
                        {t("changes.comment")}
                        <textarea
                            rows="3"
                            value={comment}
                            onChange={(event) => setComment(event.target.value)}
                            placeholder={t("changes.commentPlaceholder")}
                        />
                    </label>
                    <label className={styles.field}>
                        {t("changes.screenshots", {count: MAX_IMAGES})}
                        <input
                            type="file"
                            accept="image/png,image/jpeg,image/webp"
                            multiple
                            onChange={({target}) => setImages(Array.from(target.files).slice(0, MAX_IMAGES))}
                            disabled={isLocked}
                        />
                    </label>
                    <div>
                        <Button disabled={isLocked || regions.length === 0} onClick={handleSubmit}>
                            {progress ? t("changes.uploading", progress) : t("changes.submit")}
                        </Button>
                    </div>
                </div>
            </li>
        </ol>
    );
}
