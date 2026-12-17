import {useState} from "react";
import {Button, SubmitButton} from "../../../../../../components/common/Buttons/Buttons.jsx";
import MultiSelectForm from "../../../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";
import {Modal} from "../../../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {NODE_TYPE_ICON, NODE_TYPES, SCRIPTS} from "../../../../../../utils/roadmap.js";
import {COMMON_TAG_OPTIONS, toTagOption} from "../../../../../../utils/tags.js";
import formStyles from "../../../ProjectForm/ProjectForm.module.css";
import styles from "./NodeModal.module.css";

const FORM_ID = "roadmap-node";
// バックエンドの RoadmapNodeRequest と揃える
const MAX_TITLE_LENGTH = 100;
const MAX_DESCRIPTION_LENGTH = 2000;
const MAX_TAGS = 10;

/** 項目の追加と編集。種類は追加するときだけ選べる。開いている間だけマウントする */
export default function NodeModal({node, project, isSubmitting, onSubmit, onClose}) {
    const {t} = useI18n();
    const [type, setType] = useState(node?.type ?? NODE_TYPES[0]);
    const [title, setTitle] = useState(node?.title ?? "");
    const [description, setDescription] = useState(node?.description ?? "");
    const [dueDate, setDueDate] = useState(node?.dueDate ?? "");
    const [assigneeIds, setAssigneeIds] = useState(node?.assignees.map(({id}) => id) ?? []);

    const [requiredTags, setRequiredTags] = useState(node?.requiredTags ?? []);
    const [script, setScript] = useState(node?.script?.type ?? SCRIPTS[0]);

    const participants = [project.owner, ...project.members.map(({user}) => user)].filter(Boolean);

    const toggleAssignee = (id) => setAssigneeIds((current) =>
        current.includes(id) ? current.filter((assigneeId) => assigneeId !== id) : [...current, id]
    );

    // アップロードではタグをカンマ区切りで送るため、カンマは区切りとして扱う
    const createTags = (input) => {
        const created = input.split(",").map((tag) => tag.trim().toLowerCase()).filter(Boolean);
        setRequiredTags([...new Set([...requiredTags, ...created])].slice(0, MAX_TAGS));
    };

    const handleSubmit = (event) => {
        event.preventDefault();
        if (isSubmitting) return;

        onSubmit({
            type, title, description,
            dueDate: type === "SCRIPT" ? null : dueDate || null,
            script: type === "SCRIPT" ? script : null,
            assigneeIds: type === "TASK" ? assigneeIds : [],
            requiredTags: type === "TASK" ? requiredTags : [],
        });
    };

    return (
        <Modal
            isOpen
            title={t(node ? "roadmap.editTitle" : "roadmap.addTitle")}
            icon={node ? "bi-pencil" : "bi-plus-lg"}
            onClose={onClose}
            closeOnEscape={false}
            footer={
                <>
                    <Button variant="secondary" onClick={onClose}>{t("common.cancel")}</Button>
                    <SubmitButton form={FORM_ID} disabled={isSubmitting}>
                        {t(isSubmitting ? "common.saving" : "common.save")}
                    </SubmitButton>
                </>
            }
        >
            <form id={FORM_ID} className={formStyles.form} onSubmit={handleSubmit}>
                {!node && (
                    <fieldset className={styles.types}>
                        <legend>{t("roadmap.type")}</legend>
                        {NODE_TYPES.map((value) => (
                            <label key={value} className={styles.type}>
                                <input
                                    type="radio"
                                    name="type"
                                    value={value}
                                    checked={value === type}
                                    onChange={() => setType(value)}
                                />
                                <span>
                                    <span className={styles.typeName}>
                                        <i className={`bi ${NODE_TYPE_ICON[value]}`} aria-hidden="true"></i>{" "}
                                        {t(`roadmap.types.${value}`)}
                                    </span>
                                    <span className={styles.typeDescription}>
                                        {t(`roadmap.typeDescriptions.${value}`)}
                                    </span>
                                </span>
                            </label>
                        ))}
                    </fieldset>
                )}

                <label className={formStyles.field}>
                    {t("roadmap.name")}
                    <input
                        type="text"
                        value={title}
                        onChange={(event) => setTitle(event.target.value)}
                        className={formStyles.control}
                        maxLength={MAX_TITLE_LENGTH}
                        pattern=".*\S.*"
                        title={t("roadmap.nameRequired")}
                        placeholder={t("roadmap.namePlaceholder")}
                        required
                    />
                </label>

                {type === "SCRIPT" ? (
                    <div>
                        <label className={formStyles.field}>
                            {t("roadmap.script")}
                            <select
                                value={script}
                                onChange={(event) => setScript(event.target.value)}
                                className={formStyles.control}
                            >
                                {SCRIPTS.map((value) => (
                                    <option key={value} value={value}>{t(`roadmap.scripts.${value}`)}</option>
                                ))}
                            </select>
                        </label>
                        <p className={styles.note}>{t(`roadmap.scriptDescriptions.${script}`)}</p>
                    </div>
                ) : (
                    <label className={formStyles.field}>
                        {t(type === "EVENT" ? "roadmap.eventDate" : "projects.dueDate")}
                        <input
                            type="date"
                            value={dueDate}
                            onChange={(event) => setDueDate(event.target.value)}
                            className={formStyles.control}
                        />
                    </label>
                )}

                {type === "TASK" && (
                    <fieldset className={styles.assignees}>
                        <legend>{t("roadmap.assignees")}</legend>
                        {participants.map(({id, displayName, address}) => (
                            <label key={id} className={styles.assignee}>
                                <input
                                    type="checkbox"
                                    checked={assigneeIds.includes(id)}
                                    onChange={() => toggleAssignee(id)}
                                />
                                <span>{displayName}</span>
                                <span className={styles.address}>{address}</span>
                            </label>
                        ))}
                    </fieldset>
                )}

                {type === "TASK" && (
                    <div>
                        <MultiSelectForm
                            initialOptions={COMMON_TAG_OPTIONS}
                            value={requiredTags.map(toTagOption)}
                            onChange={(options) => setRequiredTags(options.map(({value}) => value).slice(0, MAX_TAGS))}
                            onCreateOption={createTags}
                            placeholder={t("tags.placeholder")}
                            noOptionsMessage={() => t("tags.notFound")}
                            menuPosition="fixed" // モーダルの枠で選択肢が切れないようにする
                        >
                            {t("roadmap.requiredTags")}
                        </MultiSelectForm>
                        <p className={styles.note}>{t("roadmap.requiredTagsNote")}</p>
                    </div>
                )}

                <label className={formStyles.field}>
                    {t("roadmap.description")}
                    <textarea
                        rows="4"
                        value={description}
                        onChange={(event) => setDescription(event.target.value)}
                        className={formStyles.control}
                        maxLength={MAX_DESCRIPTION_LENGTH}
                        placeholder={t("roadmap.descriptionPlaceholder")}
                    />
                </label>
            </form>
        </Modal>
    );
}
