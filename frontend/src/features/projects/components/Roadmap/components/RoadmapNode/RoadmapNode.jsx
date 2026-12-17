import {useEffect} from "react";
import {Handle, Position, useUpdateNodeInternals} from "@xyflow/react";
import Badge from "../../../../../../components/common/Badge/Badge.jsx";
import Avatar from "../../../../../../components/common/User/Avatar/Avatar.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {formatProjectDate} from "../../../../../../utils/project.js";
import {describeInput, isNodeOverdue, NODE_STATUS_VARIANT, NODE_TYPE_ICON} from "../../../../../../utils/roadmap.js";
import styles from "./RoadmapNode.module.css";

const MAX_AVATARS = 4;

/**
 * グラフ上の 1 項目。左の端子が前の項目、右の端子が次の項目につながる。入力がある項目の左の端子は、入力ごとに分ける。
 * プロジェクトの完了の項目（isCompletion）には、右の端子が無い
 */
export default function RoadmapNode({id, data: {node, isCompletion}, selected, isConnectable}) {
    const {t, locale} = useI18n();
    const {inputs} = node;
    const inputKey = inputs.map((input) => input.id).join(",");
    const updateNodeInternals = useUpdateNodeInternals();
    const hiddenAssignees = node.assignees.length - MAX_AVATARS;

    // 端子を入れ替えても項目の大きさが同じだと、線の位置が更新されない
    useEffect(() => {
        updateNodeInternals(id);
    }, [id, inputKey, isCompletion, updateNodeInternals]);

    const classes = [
        styles.node,
        styles[node.type.toLowerCase()],
        node.status === "DONE" ? styles.done : "",
        selected ? styles.selected : "",
    ].filter(Boolean).join(" ");

    return (
        <div className={classes}>
            {inputs.length === 0 && (
                <Handle
                    type="target"
                    position={Position.Left}
                    // 入力が無いスクリプトには、つなぐ先が無い
                    isConnectable={isConnectable && node.type !== "SCRIPT"}
                    className={styles.handle}
                />
            )}

            <div className={styles.header}>
                <i className={`bi ${NODE_TYPE_ICON[node.type]}`} aria-hidden="true"></i>
                {t(`roadmap.types.${node.type}`)}
            </div>

            {inputs.length > 0 && (
                <ul className={styles.inputs}>
                    {inputs.map((input) => (
                        <li key={input.id} title={[input.name, describeInput(input, t)].join(": ")}>
                            <Handle
                                id={String(input.id)}
                                type="target"
                                position={Position.Left}
                                isConnectable={isConnectable}
                                className={styles.handle}
                            />
                            <span className={styles.inputName}>{input.name}</span>
                            <span>{input.count === null ? t("roadmap.variable") : `×${input.count}`}</span>
                        </li>
                    ))}
                </ul>
            )}

            <div className={styles.body}>
                <span className={styles.title}>{node.title}</span>

                <div className={styles.badges}>
                    <Badge variant={NODE_STATUS_VARIANT[node.status]}>
                        {t(`roadmap.statuses.${node.type}.${node.status}`)}
                    </Badge>
                    {isCompletion && <Badge variant="success">{t("roadmap.completionNode")}</Badge>}
                    {node.script?.failed && <Badge variant="danger">{t("roadmap.scriptFailedBadge")}</Badge>}
                    {node.script?.stale && <Badge variant="warning">{t("roadmap.scriptStaleBadge")}</Badge>}
                    {node.waiting && <Badge variant="neutral">{t("roadmap.waiting")}</Badge>}
                </div>

                {(node.dueDate || node.assignees.length > 0) && (
                    <div className={styles.footer}>
                        <span className={isNodeOverdue(node) ? styles.overdue : ""}>
                            {node.dueDate && formatProjectDate(node.dueDate, locale)}
                        </span>
                        <span className={styles.avatars} title={node.assignees.map(({displayName}) => displayName).join(", ")}>
                            {node.assignees.slice(0, MAX_AVATARS).map((person) => (
                                <Avatar key={person.id} url={person.avatarUrl} className={styles.avatar}>
                                    {person.displayName.charAt(0).toUpperCase()}
                                </Avatar>
                            ))}
                            {hiddenAssignees > 0 && `+${hiddenAssignees}`}
                        </span>
                    </div>
                )}
            </div>

            {!isCompletion && (
                <Handle
                    type="source"
                    position={Position.Right}
                    isConnectable={isConnectable}
                    className={styles.handle}
                />
            )}
        </div>
    );
}
