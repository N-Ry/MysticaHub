import SelectProjectField from "../../../projects/components/SelectProjectField/SelectProjectField.jsx";
import MultiSelectForm from "../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";
import styles from "./FilterForm.module.css";

const INITIAL_TAG_OPTIONS = [
    { value: 'model', label: 'モデル' },
    { value: 'animation', label: 'アニメーション' },
    { value: 'texture', label: 'テクスチャ' },
];

export default function FilterForm({ filter }) {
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
                プロジェクト
            </SelectProjectField>

            <MultiSelectForm
                value={filter.value.tags}
                initialOptions={INITIAL_TAG_OPTIONS}
                placeholder={"タグを選択、または入力して作成..."}
                noOptionsMessage={() => "タグが見つかりません"}
                onChange={handleTagChange}
                onCreateOption={handleTagCreate}
            >
                タグ
            </MultiSelectForm>

            <div className={styles.detailField}>
                <label>バージョン設定</label>
                <select value={filter.value.version} onChange={handleVersionChange}>
                    <option value="ALL">全て</option>
                    <option value="LATEST">最新版のみ</option>
                </select>
            </div>
        </div>
    );
}
