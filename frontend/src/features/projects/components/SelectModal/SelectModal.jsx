import {useEffect, useState} from "react";
import {getProjects} from "../../../../api/projectApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import FilterBar, {FilterSelect} from "../../../../components/common/Form/FilterBar/FilterBar.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import CreateModal from "../CreateModal/CreateModal.jsx";
import ProjectStatusBadge from "../ProjectStatusBadge/ProjectStatusBadge.jsx";
import styles from "./SelectModal.module.css";

/** プロジェクトを探して 1 つ選ぶモーダル。開いている間だけマウントする */
export default function SelectModal({onClose, onSelect}) {
    const {t} = useI18n();
    const [keyword, setKeyword] = useState("");
    const [sortOrder, setSortOrder] = useState("desc");
    const [projects, setProjects] = useState(null); // 読み込み中は null
    const [errorMessage, setErrorMessage] = useState(null);
    const [isCreating, setIsCreating] = useState(false);

    useEffect(() => {
        let ignore = false;

        getProjects()
            .then((data) => {
                if (!ignore) setProjects(data);
            })
            .catch((error) => {
                if (!ignore) setErrorMessage(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, []);

    const matches = (projects ?? []).filter(({name}) => name.toLowerCase().includes(keyword.toLowerCase()));
    if (sortOrder === "asc") matches.reverse(); // API は新しい順に返す

    const getMessage = () => {
        if (errorMessage) return errorMessage;
        return projects ? t("projects.empty") : t("common.loading");
    };

    return (
        <>
            <Modal isOpen title={t("projects.select")} icon="bi-kanban" onClose={onClose}>
                <FilterBar
                    placeholder={t("projects.search")}
                    onSearch={setKeyword}
                    actions={
                        <Button variant="secondary" size="sm" onClick={() => setIsCreating(true)}>
                            <i className="bi bi-plus-lg"></i> {t("projects.new")}
                        </Button>
                    }
                >
                    <FilterSelect
                        label={t("projects.sort")}
                        value={sortOrder}
                        onChange={setSortOrder}
                        options={[
                            {value: "desc", label: t("projects.newest")},
                            {value: "asc", label: t("projects.oldest")},
                        ]}
                    />
                </FilterBar>

                <div className={styles.results}>
                    {matches.length === 0 && (
                        <p className={styles.empty} role={errorMessage ? "alert" : "status"}>{getMessage()}</p>
                    )}
                    {matches.map((project) => (
                        <button
                            key={project.id}
                            type="button"
                            className={styles.project}
                            onClick={() => onSelect(project)}
                        >
                            <i className="bi bi-kanban" aria-hidden="true"></i>
                            <span className={styles.name}>{project.name}</span>
                            <ProjectStatusBadge status={project.status}/>
                        </button>
                    ))}
                </div>
            </Modal>

            {isCreating && <CreateModal onClose={() => setIsCreating(false)} onCreate={onSelect}/>}
        </>
    );
}
