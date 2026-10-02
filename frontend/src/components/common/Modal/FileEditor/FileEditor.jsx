import modalStyles from "../Modals.module.css";
import styles from "./FileEditor.module.css"
import Editor from "@monaco-editor/react";
import {CloseButton, CancelButton, SubmitButton} from "../../Buttons/Buttons.jsx";

export default function FileEditorModal({title,
                                    isOpen = false,
                                    file,
                                    value,
                                    onSave,
                                    onCancel,
                                    onChange,
                                    isSaving
                                }) {
    const getLanguage = (fileName) => {
        if (!fileName) return 'plaintext';
        if (fileName.endsWith('.json')) return 'json';
        if (fileName.endsWith('.yml') || fileName.endsWith('.yaml')) return 'yaml';
        if (fileName.endsWith('.properties')) return 'ini';
        if (fileName.endsWith('.js')) return 'javascript';
        return 'plaintext';
    };

    if (isOpen) {
        return (
            <div className={modalStyles.overlay}>
                <div className={modalStyles.content}>
                    <div className={modalStyles.header}>
                        <h4 className={modalStyles.title}>
                            <i className="bi bi-file-earmark-text"></i>
                            {title}
                        </h4>
                        <CloseButton onClick={onCancel}></CloseButton>
                    </div>
                    <div className={styles.editorWrapper}>
                        <Editor
                            height="100%"
                            language={getLanguage(file)}
                            theme="vs-dark"
                            value={value}
                            onChange={onChange}
                        />
                    </div>
                    <div className={modalStyles.footer}>
                        <CancelButton onClick={onCancel}>
                            Cancel
                        </CancelButton>
                        <SubmitButton onClick={onSave} disabled={isSaving}>
                            {isSaving ? 'Saving...' : 'Save changes'}
                        </SubmitButton>
                    </div>
                </div>
            </div>
        )
    } else {
        return null;
    }
}
