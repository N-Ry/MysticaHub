import Badge from "../../../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import UserInfo from "../../../../../../components/common/User/UserInfo/UserInfo.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {formatProjectDate} from "../../../../../../utils/project.js";
import {isNodeOverdue, NODE_STATUS_VARIANT, wouldLoop} from "../../../../../../utils/roadmap.js";
import Deliverables from "../Deliverables/Deliverables.jsx";
import ScriptDetails from "../ScriptDetails/ScriptDetails.jsx";
import TaskActions from "../TaskActions/TaskActions.jsx";
import styles from "./NodeDetails.module.css";

// イベントの状態ごとの、次にできる操作
const EVENT_ACTION = {
    TODO: {status: "DONE", labelKey: "roadmap.finishEvent", variant: "primary"},
    DONE: {status: "TODO", labelKey: "roadmap.reopenEvent", variant: "secondary"},
};

/**
 * 選んだ項目の内容と操作。前の項目は、線を引けない環境でも変えられるようここにも置く。
 * canEdit は項目を編集できるか（狭い画面では false）。taskHandlers は TaskActions に渡す操作
 */
export default function NodeDetails({
                                        node, roadmap, canEdit, isSubmitting,
                                        onChangeStatus, onRunScript, taskHandlers, onAddDeliverable, onRemoveDeliverable, onConnect, onDisconnect, onEdit, onDelete,
                                    }) {
    const {t, locale} = useI18n();
    const {nodes, edges} = roadmap;
    const action = node.type === "EVENT" && node.canChangeStatus && EVENT_ACTION[node.status];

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

            {node.type === "TASK" && (
                <TaskActions
                    node={node}
                    canReview={roadmap.canEdit}
                    isSubmitting={isSubmitting}
                    onChangeStatus={onChangeStatus}
                    {...taskHandlers}
                />
            )}

            {node.type === "SCRIPT" && (
                <ScriptDetails node={node} roadmap={roadmap} isSubmitting={isSubmitting} onRun={onRunScript}/>
            )}

            {action && (
                <div>
                    <Button
                        variant={action.variant}
                        size="sm"
                        disabled={isSubmitting}
                        onClick={() => onChangeStatus(node, action.status)}
                    >
                        {t(action.labelKey)}
                    </Button>
                </div>
            )}

            <dl className={styles.properties}>
                {node.type !== "SCRIPT" && (
                    <div>
                        <dt>{t(node.type === "EVENT" ? "roadmap.eventDate" : "projects.dueDate")}</dt>
                        <dd>{node.dueDate ? formatProjectDate(node.dueDate, locale) : t("common.notSet")}</dd>
                    </div>
                )}

                {node.type === "TASK" && (
                    <div>
                        <dt>{t("roadmap.assignees")}</dt>
                        <dd className={styles.assignees}>
                            {node.assignees.length === 0 && t("roadmap.noAssignees")}
                            {node.assignees.map((person) => <UserInfo key={person.id} user={person}/>)}
                        </dd>
                    </div>
                )}

                {node.requiredTags.length > 0 && (
                    <div>
                        <dt>{t("roadmap.requiredTags")}</dt>
                        <dd className={styles.tags}>
                            {node.requiredTags.map((tag) => <Badge key={tag}>{tag}</Badge>)}
                        </dd>
                    </div>
                )}

                {node.type === "TASK" && (
                    <div>
                        <dt>{t("roadmap.deliverables")}</dt>
                        <dd>
                            <Deliverables
                                node={node}
                                isSubmitting={isSubmitting}
                                onAdd={onAddDeliverable}
                                onRemove={onRemoveDeliverable}
                            />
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
