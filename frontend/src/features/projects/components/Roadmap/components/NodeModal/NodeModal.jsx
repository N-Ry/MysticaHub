import {useState} from "react";
import {Button, SubmitButton} from "../../../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {NODE_TYPE_ICON, NODE_TYPES} from "../../../../../../utils/roadmap.js";
import formStyles from "../../../ProjectForm/ProjectForm.module.css";
import styles from "./NodeModal.module.css";

const FORM_ID = "roadmap-node";
// バックエンドの RoadmapNodeRequest と揃える
const MAX_TITLE_LENGTH = 100;
const MAX_DESCRIPTION_LENGTH = 2000;

/** 項目の追加と編集。種類は追加するときだけ選べる。開いている間だけマウントする */
export default function NodeModal({node, project, isSubmitting, onSubmit, onClose}) {
    const {t} = useI18n();
    const [type, setType] = useState(node?.type ?? NODE_TYPES[0]);
    const [title, setTitle] = useState(node?.title ?? "");
    const [description, setDescription] = useState(node?.description ?? "");
    const [dueDate, setDueDate] = useState(node?.dueDate ?? "");
    const [assigneeIds, setAssigneeIds] = useState(node?.assignees.map(({id}) => id) ?? []);

    const participants = [project.owner, ...project.members.map(({user}) => user)].filter(Boolean);

    const toggleAssignee = (id) => setAssigneeIds((current) =>
        current.includes(id) ? current.filter((assigneeId) => assigneeId !== id) : [...current, id]
    );

    const handleSubmit = (event) => {
        event.preventDefault();
        if (isSubmitting) return;

        onSubmit({
            type, title, description,
            dueDate: dueDate || null,
            assigneeIds: type === "TASK" ? assigneeIds : [],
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

                <label className={formStyles.field}>
                    {t(type === "EVENT" ? "roadmap.eventDate" : "projects.dueDate")}
                    <input
                        type="date"
                        value={dueDate}
                        onChange={(event) => setDueDate(event.target.value)}
                        className={formStyles.control}
                    />
                </label>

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
