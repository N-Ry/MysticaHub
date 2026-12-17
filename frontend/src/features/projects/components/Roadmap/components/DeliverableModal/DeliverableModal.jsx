import {useState} from "react";
import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {toTagOption} from "../../../../../../utils/tags.js";
import UploadSection from "../../../../../files/components/UploadSection/UploadSection.jsx";
import FilePicker from "../FilePicker/FilePicker.jsx";
import styles from "./DeliverableModal.module.css";

const MODES = [
    {id: "pick", icon: "bi-files", labelKey: "roadmap.pickFile"},
    {id: "upload", icon: "bi-cloud-arrow-up", labelKey: "roadmap.uploadFile"},
];

/** 成果物の追加。アップロード済みのファイルから選ぶか、その場でアップロードする。開いている間だけマウントする */
export default function DeliverableModal({node, project, isSubmitting, onAdd, onClose}) {
    const {t} = useI18n();
    const [mode, setMode] = useState("pick");
    const isUpload = mode === "upload";

    const handleUpload = async (metadata, file) => {
        await onAdd(node, file);
        // 追加されたことを一覧で見せる。追加だけに失敗したときも、ここから選び直せる
        setMode("pick");
    };

    return (
        <Modal
            isOpen
            title={t("roadmap.addDeliverable")}
            icon="bi-file-earmark-plus"
            size={isUpload ? "lg" : "md"}
            closeOnEscape={!isUpload}
            onClose={onClose}
        >
            <div className={styles.modes} role="group" aria-label={t("roadmap.addDeliverable")}>
                {MODES.map(({id, icon, labelKey}) => (
                    <Button
                        key={id}
                        variant={id === mode ? "primary" : "secondary"}
                        size="sm"
                        aria-pressed={id === mode}
                        onClick={() => setMode(id)}
                    >
                        <i className={`bi ${icon}`}></i> {t(labelKey)}
                    </Button>
                ))}
            </div>

            {isUpload ? (
                <>
                    <UploadSection
                        initialProject={project}
                        initialTags={node.requiredTags.map(toTagOption)}
                        onFileUpload={handleUpload}
                    />
                    <p className={styles.note}>{t("roadmap.uploadNote")}</p>
                </>
            ) : (
                <FilePicker node={node} isSubmitting={isSubmitting} onAdd={onAdd}/>
            )}
        </Modal>
    );
}
