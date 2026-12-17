import {useI18n} from "../../../../../../i18n/index.js";
import styles from "./FileProblems.module.css";

/** ファイルがタスクの条件を満たしていない点。満たしていれば何も表示しない */
export default function FileProblems({node, missingTags, extensionAllowed}) {
    const {t} = useI18n();

    return (
        <>
            {missingTags.length > 0 && (
                <span className={styles.problem}>{t("roadmap.missingTags", {tags: missingTags.join(", ")})}</span>
            )}
            {!extensionAllowed && (
                <span className={styles.problem}>
                    {t("roadmap.wrongExtension", {extensions: node.allowedExtensions.join(", ")})}
                </span>
            )}
        </>
    );
}
