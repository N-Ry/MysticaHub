import Editor from "@monaco-editor/react";
import {Modal} from "../Modals.jsx";
import {Button} from "../../Buttons/Buttons.jsx";
import {getEditorLanguage} from "../../../../utils/fileType.js";
import styles from "./FileEditor.module.css";
import {useI18n} from "../../../../i18n/index.js";

export default function FileEditorModal({
                                            title,
                                            isOpen = false,
                                            file,
                                            value,
                                            onSave,
                                            onCancel,
                                            onChange,
                                            isSaving,
                                        }) {
    const {t} = useI18n();
    return (
        <Modal
            isOpen={isOpen}
            title={title}
            icon="bi-file-earmark-text"
            size="lg"
            padded={false}
            closeOnEscape={false}
            onClose={onCancel}
            footer={
                <>
                    <Button variant="secondary" onClick={onCancel}>
                        {t("common.cancel")}
                    </Button>
                    <Button onClick={onSave} disabled={isSaving}>
                        {isSaving ? t("common.saving") : t("fileManager.saveChanges")}
                    </Button>
                </>
            }
        >
            <div className={styles.editorWrapper}>
                <Editor
                    height="100%"
                    language={getEditorLanguage(file)}
                    theme="vs-dark"
                    value={value}
                    onChange={onChange}
                />
            </div>
        </Modal>
    );
}
