import Badge from "../../../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import UserInfo from "../../../../../../components/common/User/UserInfo/UserInfo.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {formatProjectDate} from "../../../../../../utils/project.js";
import {isNodeOverdue, NODE_STATUS_VARIANT, wouldLoop} from "../../../../../../utils/roadmap.js";
import styles from "./NodeDetails.module.css";

// 種類と状態ごとの、次にできる操作。マイルストーンは自動で変わるため無い
const STATUS_ACTION = {
    TASK: {
        TODO: {status: "IN_PROGRESS", labelKey: "roadmap.start", variant: "primary"},
        IN_PROGRESS: {status: "TODO", labelKey: "roadmap.stop", variant: "secondary"},
    },
    EVENT: {
        TODO: {status: "DONE", labelKey: "roadmap.finishEvent", variant: "primary"},
        DONE: {status: "TODO", labelKey: "roadmap.reopenEvent", variant: "secondary"},
    },
};

/** 選んだ項目の内容と操作。前の項目は、線を引けない環境でも変えられるようここにも置く */
export default function NodeDetails({
                                        node, roadmap, canEdit, isSubmitting,
                                        onChangeStatus, onConnect, onDisconnect, onEdit, onDelete,
                                    }) {
    const {t, locale} = useI18n();
    const {nodes, edges} = roadmap;
    const action = node.canChangeStatus && STATUS_ACTION[node.type]?.[node.status];

    const incoming = edges
        .filter(({targetId}) => targetId === node.id)
        .map((edge) => ({edge, source: nodes.find(({id}) => id === edge.sourceId)}));
    const candidates = canEdit ? nodes.filter(({id}) =>
        !incoming.some(({source}) => source.id === id) && !wouldLoop(edges, id, node.id)
    ) : [];

    return (
        <div className={styles.details}>
            <div className={styles.badges}>
                <Badge variant={NODE_STATUS_VARIANT[node.status]}>
                    {t(`roadmap.statuses.${node.type}.${node.status}`)}
                </Badge>
                {node.waiting && <Badge variant="neutral">{t("roadmap.waiting")}</Badge>}
                {isNodeOverdue(node) && <Badge variant="danger">{t("projects.overdue")}</Badge>}
            </div>

            {action && (
                <div className={styles.action}>
                    <Button
                        variant={action.variant}
                        size="sm"
                        disabled={isSubmitting}
                        onClick={() => onChangeStatus(node, action.status)}
                    >
                        {t(action.labelKey)}
                    </Button>
                    {node.type === "TASK" && node.status === "TODO" && node.waiting && (
                        <p className={styles.note}>{t("roadmap.waitingNote")}</p>
                    )}
                </div>
            )}

            <dl className={styles.properties}>
                <div>
                    <dt>{t(node.type === "EVENT" ? "roadmap.eventDate" : "projects.dueDate")}</dt>
                    <dd>{node.dueDate ? formatProjectDate(node.dueDate, locale) : t("common.notSet")}</dd>
                </div>

                {node.type === "TASK" && (
                    <div>
                        <dt>{t("roadmap.assignees")}</dt>
                        <dd className={styles.assignees}>
                            {node.assignees.length === 0 && t("roadmap.noAssignees")}
                            {node.assignees.map((person) => <UserInfo key={person.id} user={person}/>)}
                        </dd>
                    </div>
                )}

                <div>
                    <dt>{t("roadmap.description")}</dt>
                    <dd className={styles.description}>{node.description || t("common.none")}</dd>
                </div>

                <div>
                    <dt>{t("roadmap.predecessors")}</dt>
                    <dd>
                        {incoming.length === 0 && t("common.none")}
                        <ul className={styles.predecessors}>
                            {incoming.map(({edge, source}) => (
                                <li key={edge.id}>
                                    <span>{source.title}</span>
                                    {canEdit && (
                                        <button
                                            type="button"
                                            disabled={isSubmitting}
                                            aria-label={t("roadmap.removePredecessor", {name: source.title})}
                                            onClick={() => onDisconnect(edge.id)}
                                        >
                                            <i className="bi bi-x-lg"></i>
                                        </button>
                                    )}
                                </li>
                            ))}
                        </ul>
                        {candidates.length > 0 && (
                            <select
                                className={styles.select}
                                aria-label={t("roadmap.addPredecessor")}
                                value=""
                                disabled={isSubmitting}
                                onChange={(event) => onConnect(Number(event.target.value), node.id)}
                            >
                                <option value="">{t("roadmap.addPredecessor")}</option>
                                {candidates.map(({id, title}) => <option key={id} value={id}>{title}</option>)}
                            </select>
                        )}
                    </dd>
                </div>
            </dl>

            {canEdit && (
                <div className={styles.footer}>
                    <Button variant="ghost" size="sm" disabled={isSubmitting} onClick={() => onDelete(node)}>
                        <i className="bi bi-trash"></i> {t("common.delete")}
                    </Button>
                    <Button variant="secondary" size="sm" disabled={isSubmitting} onClick={() => onEdit(node)}>
                        <i className="bi bi-pencil"></i> {t("common.edit")}
                    </Button>
                </div>
            )}
        </div>
    );
}
