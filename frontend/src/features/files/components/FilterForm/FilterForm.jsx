import SelectProjectField from "../../../projects/components/SelectProjectField/SelectProjectField.jsx";
import MultiSelectForm from "../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";
import styles from "./FilterForm.module.css";
import {useI18n} from "../../../../i18n/index.js";

const INITIAL_TAG_OPTIONS = [
    { value: 'model', labelKey: 'tags.model' },
    { value: 'animation', labelKey: 'tags.animation' },
    { value: 'texture', labelKey: 'tags.texture' },
];

export default function FilterForm({ filter }) {
    const {t} = useI18n();
    const handleProjectChange = (project) => {
        filter.setValue({ ...filter.value, project });
    };

    const handleTagChange = (newValue) => {
        filter.setValue({ ...filter.value, tags: newValue });
    };

    const handleTagCreate = (inputValue) => {
        const newOption = { value: inputValue.toLowerCase(), label: inputValue };
        filter.setValue({
            ...filter.value,
            tags: [...(filter.value.tags || []), newOption]
        });
    };

    const handleVersionChange = (event) => {
        filter.setValue({ ...filter.value, version: event.target.value });
    };

    return (
        <div className={styles.detailBody}>
            <SelectProjectField
                onSelect={handleProjectChange}
                value={filter.value.project.name}
            >
                {t("files.field.project")}
            </SelectProjectField>

            <MultiSelectForm
                value={filter.value.tags}
                initialOptions={INITIAL_TAG_OPTIONS.map(({value, labelKey}) => ({value, label: t(labelKey)}))}
                placeholder={t("tags.placeholder")}
                noOptionsMessage={() => t("tags.notFound")}
                onChange={handleTagChange}
                onCreateOption={handleTagCreate}
            >
                {t("files.field.tags")}
            </MultiSelectForm>

            <div className={styles.detailField}>
                <label>{t("files.field.versionFilter")}</label>
                <select value={filter.value.version} onChange={handleVersionChange}>
                    <option value="ALL">{t("files.field.allVersions")}</option>
                    <option value="LATEST">{t("files.field.latestOnly")}</option>
                </select>
            </div>
        </div>
    );
}
