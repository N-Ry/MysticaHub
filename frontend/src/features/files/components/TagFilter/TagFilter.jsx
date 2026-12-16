import MultiSelectForm from "../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";
import {useI18n} from "../../../../i18n/index.js";

const TAG_OPTIONS = [
    {value: "model", labelKey: "tags.model"},
    {value: "animation", labelKey: "tags.animation"},
    {value: "texture", labelKey: "tags.texture"},
];

/** タグでの絞り込み。一覧にないタグも、入力して指定できる */
export default function TagFilter({value, onChange}) {
    const {t} = useI18n();

    return (
        <MultiSelectForm
            value={value}
            initialOptions={TAG_OPTIONS.map(({value, labelKey}) => ({value, label: t(labelKey)}))}
            menuPosition="fixed" // モーダルの枠で選択肢が切れないようにする
            placeholder={t("files.allTags")}
            noOptionsMessage={() => t("tags.notFound")}
            onChange={onChange}
            onCreateOption={(input) => onChange([...value, {value: input.toLowerCase(), label: input}])}
        >
            {t("files.field.tags")}
        </MultiSelectForm>
    );
}
