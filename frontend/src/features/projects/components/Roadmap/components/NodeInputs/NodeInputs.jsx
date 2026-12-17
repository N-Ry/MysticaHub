import {Link} from "react-router-dom";
import {useI18n} from "../../../../../../i18n/index.js";
import {describeInput} from "../../../../../../utils/roadmap.js";
import styles from "./NodeInputs.module.css";

/** スクリプトとマイルストーンの入力ごとの条件と、つながっている項目から集まったファイル */
export default function NodeInputs({node, roadmap}) {
    const {t} = useI18n();

    // 入力は前の項目の成果物なので、名前はすでに届いている
    const files = new Map(
        roadmap.nodes.flatMap(({deliverables}) => deliverables).map((file) => [file.fileId, file]));

    return (
        <>
            {node.inputs.map((input) => (
                <div key={input.id} className={styles.input}>
                    <div className={styles.inputHeader}>
                        <strong>{input.name}</strong>
                        <span>
                            {t(input.count === null ? "roadmap.variableProgress" : "roadmap.fixedProgress", {
                                current: input.fileIds.length, count: input.count,
                            })}
                        </span>
                    </div>
                    <p className={styles.description}>{describeInput(input, t)}</p>
                    {input.fileIds.length === 0 && (
                        <p className={styles.description}>{t("roadmap.noInputFiles")}</p>
                    )}
                    <ul className={styles.inputs}>
                        {input.fileIds.map((id) => (
                            <li key={id}><Link to={`/files/${id}`}>{files.get(id).name}</Link></li>
                        ))}
                    </ul>
                </div>
            ))}
        </>
    );
}
