import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {isFilled} from "../../../../../../utils/roadmap.js";
import Deliverables from "../Deliverables/Deliverables.jsx";
import actionStyles from "../TaskActions/TaskActions.module.css";
import NodeInputs from "../NodeInputs/NodeInputs.jsx";
import detailStyles from "../NodeDetails/NodeDetails.module.css";
import styles from "./ScriptDetails.module.css";

/** スクリプトの実行と、入力・出力のファイル。roadmap.canEdit は、実行できる人か */
export default function ScriptDetails({node, roadmap, isSubmitting, onRun}) {
    const {t, locale} = useI18n();
    const {script, status} = node;
    const hasOutput = node.deliverables.length > 0;

    const getNote = () => {
        if (script.canRun) return null;
        if (status === "IN_PROGRESS") return t("roadmap.scriptRunning");
        if (!roadmap.canEdit) return null;
        if (node.inputs.length === 0) return t("roadmap.scriptNeedsInputs");
        return t(isFilled(node) ? "roadmap.scriptNeedsDone" : "roadmap.scriptNeedsFiles");
    };
    const note = getNote();

    return (
        <>
            <div className={actionStyles.actions}>
                {script.ranBy && (
                    <p>{t("roadmap.ranBy", {
                        name: script.ranBy.displayName,
                        date: new Date(script.ranAt).toLocaleString(locale),
                    })}</p>
                )}
                {script.failed && <p className={styles.failed}>{t("roadmap.scriptFailed")}</p>}
                {script.stale && <p className={styles.stale}>{t("roadmap.scriptStale")}</p>}
                {roadmap.canEdit && (
                    <div className={actionStyles.buttons}>
                        <Button size="sm" disabled={isSubmitting || !script.canRun} onClick={() => onRun(node)}>
                            <i className="bi bi-play-fill"></i> {t(hasOutput ? "roadmap.rerun" : "roadmap.run")}
                        </Button>
                    </div>
                )}
                {note && <p>{note}</p>}
            </div>

            <dl className={detailStyles.properties}>
                <div>
                    <dt>{t("roadmap.script")}</dt>
                    <dd>
                        {t(`roadmap.scripts.${script.type}`)}
                        <p className={styles.description}>{t(`roadmap.scriptDescriptions.${script.type}`)}</p>
                    </dd>
                </div>
                <div>
                    <dt>{t("roadmap.inputs")}</dt>
                    <dd>
                        {node.inputs.length === 0 && t("roadmap.noScriptInputs")}
                        <NodeInputs node={node} roadmap={roadmap}/>
                    </dd>
                </div>
                <div>
                    <dt>{t("roadmap.scriptOutput")}</dt>
                    <dd>{hasOutput ? <Deliverables node={node}/> : t("roadmap.noScriptOutput")}</dd>
                </div>
            </dl>
        </>
    );
}
