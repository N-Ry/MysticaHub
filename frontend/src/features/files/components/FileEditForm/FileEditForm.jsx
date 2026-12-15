import {useState} from "react";
import {CancelButton, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import MultiSelectForm from "../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";
import styles from "./FileEditForm.module.css";
import {useI18n} from "../../../../i18n/index.js";

const MAX_TEXT_LENGTH = 255;
const DEFAULT_VERSION = 1000; // ver. 1.0

const INITIAL_TAG_OPTIONS = [
    {value: "model", label: "model"},
    {value: "animation", label: "animation"},
    {value: "texture", label: "texture"},
];

const toOption = (tag) => ({value: tag, label: tag});

export default function FileEditForm({file, isSaving, onSave, onCancel}) {
    const {t} = useI18n();
    const version = file.version ?? DEFAULT_VERSION;

    const [name, setName] = useState(file.name);
    const [tags, setTags] = useState(file.tags ?? []);
    const [major, setMajor] = useState(String(Math.trunc(version / 1000)));
    const [minor, setMinor] = useState(String(version % 1000));
    const [isPublic, setIsPublic] = useState(Boolean(file.isPublic));
    const [comment, setComment] = useState(file.comment ?? "");

    const handleSubmit = (event) => {
        event.preventDefault();
        onSave({name, tags, version: Number(major) * 1000 + Number(minor), isPublic, comment});
    };

    return (
        <form className={styles.form} onSubmit={handleSubmit}>
            <label className={styles.field}>
                {t("files.field.name")}
                <input
                    type="text"
                    value={name}
                    onChange={(event) => setName(event.target.value)}
                    className={styles.control}
                    maxLength={MAX_TEXT_LENGTH}
                    pattern=".*\S.*"
                    title={t("files.field.nameRequired")}
                    required
                />
            </label>

            <MultiSelectForm
                initialOptions={INITIAL_TAG_OPTIONS}
                value={tags.map(toOption)}
                onChange={(options) => setTags(options.map(({value}) => value))}
                onCreateOption={(input) => setTags([...tags, input.trim().toLowerCase()])}
                placeholder={t("tags.placeholder")}
                noOptionsMessage={() => t("tags.notFound")}
            >
                {t("files.field.tags")}
            </MultiSelectForm>

            <fieldset className={styles.version}>
                <legend>{t("files.field.version")}</legend>
                <div className={styles.versionInputs}>
                    <span>ver.</span>
                    <input
                        type="number"
                        aria-label={t("files.field.major")}
                        value={major}
                        onChange={(event) => setMajor(event.target.value)}
                        className={styles.control}
                        min="1"
                        max="999"
                        required
                    />
                    <span>.</span>
                    <input
                        type="number"
                        aria-label={t("files.field.minor")}
                        value={minor}
                        onChange={(event) => setMinor(event.target.value)}
                        className={styles.control}
                        min="0"
                        max="999"
                        required
                    />
                </div>
            </fieldset>

            <label className={styles.field}>
                {t("files.field.visibility")}
                <select
                    value={String(isPublic)}
                    onChange={(event) => setIsPublic(event.target.value === "true")}
                    className={styles.control}
                >
                    <option value="true">{t("files.field.public")}</option>
                    <option value="false">{t("files.field.private")}</option>
                </select>
            </label>

            <label className={styles.field}>
                {t("files.field.comment")}
                <textarea
                    rows="4"
                    value={comment}
                    onChange={(event) => setComment(event.target.value)}
                    className={styles.control}
                    maxLength={MAX_TEXT_LENGTH}
                    placeholder={t("files.field.commentPlaceholder")}
                />
            </label>

            <div className={styles.actions}>
                <CancelButton onClick={onCancel} disabled={isSaving}>{t("common.cancel")}</CancelButton>
                <SubmitButton disabled={isSaving}>{isSaving ? t("common.saving") : t("common.save")}</SubmitButton>
            </div>
        </form>
    );
}
