import {useI18n} from "../../../../i18n/index.js";
import styles from "./ProjectProgress.module.css";

/** 完了したタスクの割合。タスクが無ければ、割合の代わりに「なし」と表示する */
export default function ProjectProgress({progress: {total, done}}) {
    const {t} = useI18n();
    if (total === 0) return t("common.none");

    return (
        <div className={styles.progress}>
            <progress max={total} value={done} aria-label={t("projects.progress")}></progress>
            <span>{t("projects.progressValue", {done, total})}</span>
        </div>
    );
}
