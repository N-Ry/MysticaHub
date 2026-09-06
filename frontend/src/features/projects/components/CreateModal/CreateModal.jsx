// src/features/files/components/CreateProjectModal.jsx
import { useState } from 'react';
import styles from "./CreateModal.module.css";

const CreateModal = ({ isOpen, onClose, onCreate }) => {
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
                    <h3>新規プロジェクト作成</h3>
                    <button type="button" className={styles.closeBtn} onClick={onClose} disabled={isSubmitting}>
                        <i className="bi bi-x-lg"></i>
                    </button>
                </div>

                <form onSubmit={handleSubmit} className={styles.modalBody}>
                    <div className="form-group">
                        <label>プロジェクト名 <span className="text-danger">*</span></label>
                        <input
                            type="text"
                            className="form-control"
                            value={projectName}
                            onChange={(e) => setProjectName(e.target.value)}
                            placeholder="例: 新規開発プロジェクト"
                            autoFocus
                            required
                        />
                    </div>

                    <div className={styles.modalFooter}>
                        <button type="button" className="btn btn-outline" onClick={onClose} disabled={isSubmitting}>
                            キャンセル
                        </button>
                        <button type="submit" className="btn btn-primary" disabled={isSubmitting}>
                            {isSubmitting ? '作成中...' : '作成する'}
                        </button>
                    </div>
                </form>
            </div>
        </div>
    );
};

export default CreateModal;
