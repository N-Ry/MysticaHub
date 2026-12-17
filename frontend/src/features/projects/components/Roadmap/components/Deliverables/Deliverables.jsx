import {Link} from "react-router-dom";
import Badge from "../../../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import FileProblems from "../FileProblems/FileProblems.jsx";
import styles from "./Deliverables.module.css";

/** タスクの成果物の一覧。提出してからは変更できない */
export default function Deliverables({node, isSubmitting, onAdd, onRemove}) {
    const {t} = useI18n();
    const canChange = node.canChangeStatus && ["TODO", "IN_PROGRESS"].includes(node.status);

    return (
        <>
            {node.deliverables.length === 0 && t("roadmap.noDeliverables")}
            <ul className={styles.list}>
                {node.deliverables.map((deliverable) => {
                    // 閲覧できない非公開のファイルは、名前が届かない
                    const name = deliverable.name ?? t("roadmap.privateFile");

                    return (
                        <li key={deliverable.id}>
                            <span className={styles.name}>
                                {deliverable.fileId
                                    ? <Link to={`/files/${deliverable.fileId}`}>{name}</Link>
                                    : name}
                                <FileProblems
                                    node={node}
                                    missingTags={deliverable.missingTags}
                                    extensionAllowed={deliverable.extensionAllowed}
                                />
                            </span>
                            {deliverable.state === "PRIVATE" && deliverable.name && (
                                <Badge variant="warning">{t("roadmap.privateBadge")}</Badge>
                            )}
                            {deliverable.state === "DELETED" && (
                                <Badge variant="danger">{t("roadmap.deletedFile")}</Badge>
                            )}
                            {canChange && (
                                <button
                                    type="button"
                                    disabled={isSubmitting}
                                    aria-label={t("roadmap.removeDeliverable", {name})}
                                    onClick={() => onRemove(node, deliverable)}
                                >
                                    <i className="bi bi-x-lg"></i>
                                </button>
                            )}
                        </li>
                    );
                })}
            </ul>
            {canChange && (
                <Button variant="secondary" size="sm" disabled={isSubmitting} onClick={() => onAdd(node)}>
                    <i className="bi bi-plus-lg"></i> {t("roadmap.addDeliverable")}
                </Button>
            )}
        </>
    );
}
