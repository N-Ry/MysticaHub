import {useEffect, useState} from "react";
import {getMemberCandidates} from "../../../../api/projectApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import FilterBar from "../../../../components/common/Form/FilterBar/FilterBar.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import UserInfo from "../../../../components/common/User/UserInfo/UserInfo.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import styles from "./AddMemberModal.module.css";

/** 続けて追加できるよう、追加しても閉じない。開いている間だけマウントする */
export default function AddMemberModal({project, isSubmitting, onAdd, onClose}) {
    const {t} = useI18n();
    const [candidates, setCandidates] = useState(null); // 読み込み中は null
    const [errorMessage, setErrorMessage] = useState(null);
    const [keyword, setKeyword] = useState("");

    useEffect(() => {
        let ignore = false;

        getMemberCandidates(project.id)
            .then((data) => {
                if (!ignore) setCandidates(data);
            })
            .catch((error) => {
                if (!ignore) setErrorMessage(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [project.id]);

    const joinedIds = new Set(project.members.map(({user}) => user.id));
    const matches = (candidates ?? []).filter((user) =>
        !joinedIds.has(user.id)
        && `${user.displayName}\n${user.address ?? ""}`.toLowerCase().includes(keyword.toLowerCase())
    );

    const getMessage = () => {
        if (errorMessage) return errorMessage;
        if (!candidates) return t("common.loading");
        return keyword ? t("search.noResults") : t("projects.noCandidates");
    };

    return (
        <Modal isOpen title={t("projects.addMember")} icon="bi-person-plus" onClose={onClose}>
            <FilterBar placeholder={t("projects.searchMember")} onSearch={setKeyword}/>

            <div className={styles.results}>
                {matches.length === 0 && (
                    <p className={styles.empty} role={errorMessage ? "alert" : "status"}>{getMessage()}</p>
                )}
                {matches.map((user) => (
                    <div key={user.id} className={styles.person}>
                        <div className={styles.user}><UserInfo user={user}/></div>
                        <Button
                            variant="secondary"
                            size="sm"
                            disabled={isSubmitting}
                            aria-label={`${t("projects.add")}: ${user.displayName}`}
                            onClick={() => onAdd(user)}
                        >
                            {t("projects.add")}
                        </Button>
                    </div>
                ))}
            </div>
        </Modal>
    );
}
