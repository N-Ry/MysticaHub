import MultiSelectForm from "../../../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {EXTENSION_OPTIONS, MAX_EXTENSIONS, toExtensionOption} from "../../../../../../utils/roadmap.js";
import {COMMON_TAG_OPTIONS, toTagOption} from "../../../../../../utils/tags.js";
import styles from "./FileTypeFields.module.css";

const MAX_TAGS = 10; // バックエンドの RoadmapFileType と揃える

/** ファイルの条件（タグと拡張子）。onChange には、変わった方だけを {tags} か {extensions} で渡す */
export default function FileTypeFields({
                                           tags, extensions, onChange,
                                           tagsLabel, extensionsLabel, tagsNote, extensionsNote,
                                       }) {
    const {t} = useI18n();

    const changeTags = (values) => onChange({tags: [...new Set(values)].slice(0, MAX_TAGS)});
    const changeExtensions = (values) => onChange({extensions: [...new Set(values)].slice(0, MAX_EXTENSIONS)});

    // アップロードではタグをカンマ区切りで送るため、カンマは区切りとして扱う
    const createTags = (input) => changeTags(
        [...tags, ...input.split(",").map((tag) => tag.trim().toLowerCase()).filter(Boolean)]);

    const createExtensions = (input) => changeExtensions(
        [...extensions, ...(input.toLowerCase().match(/[a-z0-9]{1,20}/g) ?? [])]);

    return (
        <>
            <div>
                <MultiSelectForm
                    initialOptions={COMMON_TAG_OPTIONS}
                    value={tags.map(toTagOption)}
                    onChange={(options) => changeTags(options.map(({value}) => value))}
                    onCreateOption={createTags}
                    placeholder={t("tags.placeholder")}
                    noOptionsMessage={() => t("tags.notFound")}
                    menuPosition="fixed" // モーダルの枠で選択肢が切れないようにする
                >
                    {tagsLabel}
                </MultiSelectForm>
                {tagsNote && <p className={styles.note}>{tagsNote}</p>}
            </div>
            <div>
                <MultiSelectForm
                    initialOptions={EXTENSION_OPTIONS}
                    value={extensions.map(toExtensionOption)}
                    onChange={(options) => changeExtensions(options.map(({value}) => value))}
                    onCreateOption={createExtensions}
                    placeholder={t("roadmap.extensionPlaceholder")}
                    noOptionsMessage={() => t("roadmap.noExtensions")}
                    menuPosition="fixed"
                >
                    {extensionsLabel}
                </MultiSelectForm>
                {extensionsNote && <p className={styles.note}>{extensionsNote}</p>}
            </div>
        </>
    );
}
