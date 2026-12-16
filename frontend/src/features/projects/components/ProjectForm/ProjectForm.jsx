import {useState} from "react";
import {useI18n} from "../../../../i18n/index.js";
import {PROJECT_STATUSES} from "../../../../utils/project.js";
import styles from "./ProjectForm.module.css";

// バックエンドの ProjectRequest と揃える
const MAX_NAME_LENGTH = 100;
const MAX_DESCRIPTION_LENGTH = 2000;

/** 作成と編集で共通の入力欄。送信ボタンは children か、id を form 属性に指定した外側のボタンで置く */
export default function ProjectForm({id, project, onSubmit, children}) {
    const {t} = useI18n();
    const [name, setName] = useState(project?.name ?? "");
    const [description, setDescription] = useState(project?.description ?? "");
    const [status, setStatus] = useState(project?.status ?? PROJECT_STATUSES[0]);
    const [startDate, setStartDate] = useState(project?.startDate ?? "");
    const [dueDate, setDueDate] = useState(project?.dueDate ?? "");

    const hasInvalidDates = Boolean(startDate && dueDate && dueDate < startDate);

    const handleSubmit = (event) => {
        event.preventDefault();
        if (hasInvalidDates) return;

        onSubmit({name, description, status, startDate: startDate || null, dueDate: dueDate || null});
    };

    return (
        <form id={id} className={styles.form} onSubmit={handleSubmit}>
            <label className={styles.field}>
                {t("projects.name")}
                <input
                    type="text"
                    value={name}
                    onChange={(event) => setName(event.target.value)}
                    className={styles.control}
                    maxLength={MAX_NAME_LENGTH}
                    pattern=".*\S.*"
                    title={t("projects.nameRequired")}
                    placeholder={t("projects.namePlaceholder")}
                    required
                />
            </label>

            <label className={styles.field}>
                {t("projects.description")}
                <textarea
                    rows="4"
                    value={description}
                    onChange={(event) => setDescription(event.target.value)}
                    className={styles.control}
                    maxLength={MAX_DESCRIPTION_LENGTH}
                    placeholder={t("projects.descriptionPlaceholder")}
                />
            </label>

            <label className={styles.field}>
                {t("projects.status")}
                <select
                    value={status}
                    onChange={(event) => setStatus(event.target.value)}
                    className={styles.control}
                >
                    {PROJECT_STATUSES.map((value) => (
                        <option key={value} value={value}>{t(`projects.statuses.${value}`)}</option>
                    ))}
                </select>
            </label>

            <div className={styles.dates}>
                <label className={styles.field}>
                    {t("projects.startDate")}
                    <input
                        type="date"
                        value={startDate}
                        onChange={(event) => setStartDate(event.target.value)}
                        className={styles.control}
                    />
                </label>
                <label className={styles.field}>
                    {t("projects.dueDate")}
                    <input
                        type="date"
                        value={dueDate}
                        onChange={(event) => setDueDate(event.target.value)}
                        className={styles.control}
                        aria-invalid={hasInvalidDates}
                    />
                </label>
            </div>
            {hasInvalidDates && <p className={styles.error} role="alert">{t("projects.invalidDates")}</p>}

            {children}
        </form>
    );
}
