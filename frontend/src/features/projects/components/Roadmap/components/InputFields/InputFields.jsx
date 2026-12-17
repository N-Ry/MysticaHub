import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import formStyles from "../../../ProjectForm/ProjectForm.module.css";
import FileTypeFields from "../FileTypeFields/FileTypeFields.jsx";
import styles from "./InputFields.module.css";

// バックエンドの RoadmapInputRequest と RoadmapNodeRequest に揃える
const MAX_NAME_LENGTH = 50;
const MAX_COUNT = 100;
const MAX_INPUTS = 10;

/**
 * スクリプトとマイルストーンの入力の編集。inputs: [{key, id, name, tags, extensions, count, isAnyCount}]。
 * key は画面の中だけで使い、まだ保存していない入力を見分ける。isAnyCount なら count は使わない。
 * isRequired なら、最後の 1 つは削除できない。onChange には、いまの inputs から次の値を作る関数を渡す
 */
export default function InputFields({inputs, note, isRequired, onChange, onAdd}) {
    const {t} = useI18n();

    const update = (key, changes) => onChange(
        (current) => current.map((input) => input.key === key ? {...input, ...changes} : input));

    return (
        <fieldset className={styles.inputs}>
            <legend>{t("roadmap.inputs")}</legend>
            <p className={styles.note}>{note}</p>

            {inputs.map(({key, name, tags, extensions, count, isAnyCount}) => (
                <div key={key} className={styles.input}>
                    <div className={styles.row}>
                        <label className={formStyles.field}>
                            {t("roadmap.inputName")}
                            <input
                                type="text"
                                value={name}
                                onChange={(event) => update(key, {name: event.target.value})}
                                className={formStyles.control}
                                maxLength={MAX_NAME_LENGTH}
                                pattern=".*\S.*"
                                title={t("roadmap.inputNameRequired")}
                                placeholder={t("roadmap.inputNamePlaceholder")}
                                required
                            />
                        </label>
                        {(!isRequired || inputs.length > 1) && (
                            <button
                                type="button"
                                className={styles.remove}
                                aria-label={t("roadmap.removeInput", {name})}
                                onClick={() => onChange((current) => current.filter((input) => input.key !== key))}
                            >
                                <i className="bi bi-trash"></i>
                            </button>
                        )}
                    </div>

                    <div className={styles.count}>
                        <label className={formStyles.field}>
                            {t("roadmap.inputCount")}
                            <input
                                type="number"
                                value={count}
                                onChange={(event) => update(key, {count: event.target.value})}
                                className={formStyles.control}
                                min="1"
                                max={MAX_COUNT}
                                step="1"
                                disabled={isAnyCount}
                                required
                            />
                        </label>
                        <label className={styles.any}>
                            <input
                                type="checkbox"
                                checked={isAnyCount}
                                onChange={(event) => update(key, {
                                    isAnyCount: event.target.checked,
                                    // 正しくない値のまま無効にすると、直せずに保存もできなくなる
                                    count: Number(count) >= 1 ? count : 1,
                                })}
                            />
                            {t("roadmap.countAny")}
                        </label>
                    </div>

                    <FileTypeFields
                        tags={tags}
                        extensions={extensions}
                        onChange={(changes) => update(key, changes)}
                        tagsLabel={t("roadmap.inputTags")}
                        extensionsLabel={t("roadmap.inputExtensions")}
                    />
                </div>
            ))}

            {inputs.length < MAX_INPUTS && (
                <div>
                    <Button variant="secondary" size="sm" onClick={onAdd}>
                        <i className="bi bi-plus-lg"></i> {t("roadmap.addInput")}
                    </Button>
                </div>
            )}
        </fieldset>
    );
}
