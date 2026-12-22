import {Link} from "react-router-dom";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {useI18n} from "../../../../i18n/index.js";
import ProjectTaskRows from "../ProjectTaskRows/ProjectTaskRows.jsx";
import styles from "./TaskList.module.css";

const WORLD_PAGE = "/server?tab=world";

const TASK_VIEW = {
    RETURNED_CHANGE: {icon: "bi-arrow-return-left", to: WORLD_PAGE},
    FAILED_OVERRIDE: {icon: "bi-x-circle", to: WORLD_PAGE},
    REVIEW_CHANGE: {icon: "bi-clipboard-check", to: WORLD_PAGE},
    MERGE_CHANGE: {icon: "bi-box-arrow-in-down", to: WORLD_PAGE},
    REVIEW_OVERRIDE: {icon: "bi-clipboard-check", to: WORLD_PAGE},
    APPLY_OVERRIDE: {icon: "bi-globe-asia-australia", to: WORLD_PAGE},
    PENDING_USER: {icon: "bi-person-check", to: "/users?view=pending"},
};

/** 自分の対応を待っているもの。何も無ければ表示しない */
export default function TaskList({tasks, projectTasks}) {
    const {t} = useI18n();

    if (tasks.length === 0 && projectTasks.length === 0) return null;

    return (
        <Card title={t("dashboard.tasks")} padded={false}>
            <ul className={styles.list}>
                {tasks.map(({type, count}) => (
                    <li key={type}>
                        <Link to={TASK_VIEW[type].to} className={styles.row}>
                            <i className={`bi ${TASK_VIEW[type].icon} ${styles.icon}`}></i>
                            <span className={styles.label}>{t(`dashboard.taskTypes.${type}`)}</span>
                            <Badge variant="warning">{count}</Badge>
                            <i className={`bi bi-chevron-right ${styles.arrow}`}></i>
                        </Link>
                    </li>
                ))}
                <ProjectTaskRows tasks={projectTasks}/>
            </ul>
        </Card>
    );
}
