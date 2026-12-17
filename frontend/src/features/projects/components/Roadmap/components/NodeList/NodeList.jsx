import Badge from "../../../../../../components/common/Badge/Badge.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {NODE_STATUS_VARIANT, NODE_TYPE_ICON} from "../../../../../../utils/roadmap.js";
import styles from "./NodeList.module.css";

/** 狭い画面で、グラフの代わりに表示する一覧。位置をもとに、グラフの左から右の順に並べる */
export default function NodeList({nodes, completionNodeId, onSelect}) {
    const {t} = useI18n();
    const sorted = [...nodes].sort((a, b) => a.x - b.x || a.y - b.y);

    return (
        <ul className={styles.list}>
            {sorted.map((node) => (
                <li key={node.id}>
                    <button type="button" className={styles.row} onClick={() => onSelect(node.id)}>
                        <i
                            className={`bi ${NODE_TYPE_ICON[node.type]}`}
                            role="img"
                            aria-label={t(`roadmap.types.${node.type}`)}
                        ></i>
                        <span className={styles.title}>{node.title}</span>
                        {node.id === completionNodeId && (
                            <Badge variant="success">{t("roadmap.completionNode")}</Badge>
                        )}
                        <Badge variant={NODE_STATUS_VARIANT[node.status]}>
                            {t(`roadmap.statuses.${node.type}.${node.status}`)}
                        </Badge>
                    </button>
                </li>
            ))}
        </ul>
    );
}
