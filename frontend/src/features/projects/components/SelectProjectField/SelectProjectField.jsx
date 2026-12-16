import styles from "./SelectProjectField.module.css";
import {useState} from "react";
import SelectModal from "../SelectModal/SelectModal.jsx";
import {useI18n} from "../../../../i18n/index.js";

export default function SelectProjectField({children, onSelect, value}) {
    const {t} = useI18n();
    const [isProjectModalOpen, setIsProjectModalOpen] = useState(false); //[cite: 5]

    const handleProjectSelect = (project) => {
        onSelect(project); //[cite: 5]

        setIsProjectModalOpen(false); //[cite: 5]
    };

    const handleClear = (e) => {
        e.stopPropagation();
        onSelect({
            name: '',
            id: null,
            createdAt: null,
        });
    };

    return (
        <>
            <div className={styles.form}>
                <label>{children}</label>
                <div
                    className={styles.projectSelectTrigger}
                    onClick={() => setIsProjectModalOpen(true)}
                >
                    {value ? (
                        <span>
                            <i className="bi bi-folder2-open"></i>
                            {value}
                        </span>
                    ) : (
                        <span className="text-secondary">
                            {t("projects.selectPlaceholder")}
                        </span>
                    )}

                    <div className={styles.iconContainer}>
                        {value && (
                            <i
                                className={`bi bi-x ${styles.clearIcon}`}
                                onClick={handleClear}
                                title={t("projects.clear")}
                            ></i>
                        )}
                        <i className="bi bi-chevron-down"></i>
                    </div>
                </div>
            </div>
            {isProjectModalOpen && (
                <SelectModal
                    onClose={() => setIsProjectModalOpen(false)}
                    onSelect={handleProjectSelect}
                />
            )}
        </>
    )
}
