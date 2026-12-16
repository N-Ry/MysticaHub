import {useState} from "react";
import {Link} from "react-router-dom";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatProjectDate, isOverdue} from "../../../../utils/project.js";
import {getTaskPath} from "../../../../utils/roadmap.js";
import rowStyles from "../TaskList/TaskList.module.css";
import styles from "./ProjectTaskRows.module.css";

const VISIBLE_COUNT = 5;

const TYPE_VIEW = {
    REVIEW: {icon: "bi-clipboard-check", variant: "warning"},
    RETURNED: {icon: "bi-arrow-return-left", variant: "danger"},
    DUE: {icon: "bi-calendar-event", variant: "warning"},
};

/** TaskList の中に並べる、自分の対応を待っているプロジェクトのタスク */
export default function ProjectTaskRows({tasks}) {
    const {t, locale} = useI18n();
    const [isExpanded, setIsExpanded] = useState(false);
    const hiddenCount = tasks.length - VISIBLE_COUNT;

    return (
        <>
            {(isExpanded ? tasks : tasks.slice(0, VISIBLE_COUNT)).map((task) => (
                <li key={`${task.type}-${task.nodeId}`}>
                    <Link to={getTaskPath(task.projectId, task.nodeId)} className={rowStyles.row}>
                        <i className={`bi ${TYPE_VIEW[task.type].icon} ${rowStyles.icon}`}></i>
                        <span className={rowStyles.label}>
                            <span className={styles.title}>{task.title}</span>
                            <span className={styles.details}>
                                {task.projectName}
                                {task.dueDate && (
                                    <>
                                        {" · "}
                                        <span className={isOverdue(task) ? styles.overdue : ""}>
                                            {t("projects.dueDate")} {formatProjectDate(task.dueDate, locale)}
                                        </span>
                                    </>
                                )}
                            </span>
                        </span>
                        <Badge variant={TYPE_VIEW[task.type].variant}>
                            {t(task.type === "DUE" && isOverdue(task)
                                ? "projects.overdue"
                                : `dashboard.projectTaskTypes.${task.type}`)}
                        </Badge>
                        <i className={`bi bi-chevron-right ${rowStyles.arrow}`}></i>
                    </Link>
                </li>
            ))}
            {hiddenCount > 0 && (
                <li>
                    <button
                        type="button"
                        className={styles.toggle}
                        aria-expanded={isExpanded}
                        onClick={() => setIsExpanded((expanded) => !expanded)}
                    >
                        {isExpanded ? t("dashboard.showLess") : t("dashboard.showMore", {count: hiddenCount})}
                    </button>
                </li>
            )}
        </>
    );
}
