import {useI18n} from "../../../../../../i18n/index.js";
import styles from "./MissingTags.module.css";

/** ファイルに付いていない必須のタグ。足りていれば何も表示しない */
export default function MissingTags({tags}) {
    const {t} = useI18n();
    if (tags.length === 0) return null;

    return <span className={styles.missing}>{t("roadmap.missingTags", {tags: tags.join(", ")})}</span>;
}
