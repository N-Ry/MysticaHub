import { useState } from 'react';
import styles from "./CreateModal.module.css";
import {Button, CloseButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {useI18n} from "../../../../i18n/index.js";

const CreateModal = ({ isOpen, onClose, onCreate }) => {
    const {t} = useI18n();
    const [projectName, setProjectName] = useState('');
    const [isSubmitting, setIsSubmitting] = useState(false);

    if (!isOpen) return null;

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!projectName.trim()) return;

        setIsSubmitting(true);
        // TODO: 実際のAPI呼び出し（POST /api/projects 等）
        setTimeout(() => {
            const newProject = {
                id: Date.now(), // ダミーID
                name: projectName,
                createdAt: new Date().toISOString().split('T')[0]
            };
            setIsSubmitting(false);
            onCreate(newProject); // 作成したプロジェクトを親に渡す
            setProjectName('');   // フォームリセット
        }, 500);
    };

    return (
        <div className={styles.modalBackdrop}>
            <div className={styles.modalContent}>
                <div className={styles.modalHeader}>
                    <h3>{t("projects.createTitle")}</h3>
                    <CloseButton onClick={onClose} disabled={isSubmitting}/>
                </div>

                <form onSubmit={handleSubmit} className={styles.modalBody}>
                    <div className="form-group">
                        <label>{t("projects.name")} <span className="text-danger">*</span></label>
                        <input
                            type="text"
                            className="form-control"
                            value={projectName}
                            onChange={(e) => setProjectName(e.target.value)}
                            placeholder={t("projects.namePlaceholder")}
                            autoFocus
                            required
                        />
                    </div>

                    <div className={styles.modalFooter}>
                        <Button variant="secondary" onClick={onClose} disabled={isSubmitting}>
                            {t("common.cancel")}
                        </Button>
                        <Button type="submit" disabled={isSubmitting}>
                            {isSubmitting ? t("projects.creating") : t("projects.create")}
                        </Button>
                    </div>
                </form>
            </div>
        </div>
    );
};

export default CreateModal;
