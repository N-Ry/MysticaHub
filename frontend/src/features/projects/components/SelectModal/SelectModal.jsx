import { useState, useMemo, useEffect } from 'react';
import styles from './SelectModal.module.css';
import CreateModal from "../CreateModal/CreateModal.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import {useI18n} from "../../../../i18n/index.js";

const SelectModal = ({ isOpen, onClose, onSelect }) => {
    const {t} = useI18n();
    const [searchQuery, setSearchQuery] = useState('');
    const [sortOrder, setSortOrder] = useState('desc'); // 'asc' or 'desc'
    const [projects, setProjects] = useState([]);
    const [isLoading, setIsLoading] = useState(false);
    const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);

    // ダミーAPI呼び出しの想定（本来はバックエンドから取得）
    useEffect(() => {
        if (isOpen) {
            // eslint-disable-next-line react-hooks/set-state-in-effect
            setIsLoading(true);

            // TODO: 実際のAPI連携（例: fetch('/api/projects')）に置き換えてください
            setTimeout(() => {
                setProjects([
                    { id: 1, name: 'amethyst_golem', createdAt: '2026-08-01' },
                    { id: 2, name: 'gogogo_kong', createdAt: '2026-08-15' },
                    { id: 3, name: 'test_entity', createdAt: '2026-09-02' },
                ]);
                setIsLoading(false);
            }, 500);

        }
    }, [isOpen]);

    // 検索とソートのロジック
    const filteredAndSortedProjects = useMemo(() => {
        let result = projects.filter(p =>
            p.name.toLowerCase().includes(searchQuery.toLowerCase())
        );

        result.sort((a, b) => {
            const dateA = new Date(a.createdAt).getTime();
            const dateB = new Date(b.createdAt).getTime();
            return sortOrder === 'desc' ? dateB - dateA : dateA - dateB;
        });

        return result;
    }, [projects, searchQuery, sortOrder]);

    const handleCreateNew = () => {
        setIsCreateModalOpen(true);
    };

    const handleProjectCreated = (newProject) => {
        setProjects(prev => [newProject, ...prev]);
        setIsCreateModalOpen(false);
        onSelect(newProject);
    };

    if (!isOpen) return null;

    return (
        <div className={styles.modalBackdrop}>
            <div className={styles.modalContent}>

                {/* Header */}
                <div className={styles.modalHeader}>
                    <h3>{t("projects.select")}</h3>
                    <button type="button" className={styles.closeBtn} onClick={onClose}>
                        <i className="bi bi-x-lg"></i>
                    </button>
                </div>

                {/* Toolbar */}
                <div className={styles.toolbar}>
                    <div className={styles.searchBox}>
                        <i className="bi bi-search"></i>
                        <input
                            type="text"
                            placeholder={t("projects.search")}
                            value={searchQuery}
                            onChange={(e) => setSearchQuery(e.target.value)}
                        />
                    </div>

                    <select
                        className={styles.sortSelect}
                        value={sortOrder}
                        onChange={(e) => setSortOrder(e.target.value)}
                    >
                        <option value="desc">{t("projects.newest")}</option>
                        <option value="asc">{t("projects.oldest")}</option>
                    </select>

                    <Button variant="secondary" onClick={handleCreateNew}>
                        <i className="bi bi-plus-lg"></i>
                        {t("projects.new")}
                    </Button>
                </div>

                {/* List */}
                <div className={styles.listArea}>
                    {isLoading ? (
                        <div className={styles.emptyState}>{t("common.loading")}</div>
                    ) : filteredAndSortedProjects.length === 0 ? (
                        <div className={styles.emptyState}>{t("projects.empty")}</div>
                    ) : (
                        <ul className={styles.projectList}>
                            {filteredAndSortedProjects.map(project => (
                                <li
                                    key={project.id}
                                    className={styles.projectItem}
                                    onClick={() => onSelect(project)}
                                >
                                    <div className={styles.projectInfo}>
                                        <span className={styles.projectName}>
                                            <i className="bi bi-folder2-open"></i>
                                            {project.name}
                                        </span>
                                        <span className={styles.projectDate}>
                                            {project.createdAt}
                                        </span>
                                    </div>
                                    <i className={`bi bi-chevron-right ${styles.selectIcon}`}></i>
                                </li>
                            ))}
                        </ul>
                    )}
                </div>

            </div>
            <CreateModal
                isOpen={isCreateModalOpen}
                onClose={() => setIsCreateModalOpen(false)}
                onCreate={handleProjectCreated}
            />
        </div>
    );
};

export default SelectModal;
