import {useEffect, useState} from "react";
import {getUploaders} from "../../../../api/fileApi.js";
import UploaderModal from "./UploaderModal.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {useI18n} from "../../../../i18n/index.js";
import styles from "./UploaderFilter.module.css";

/** 投稿者での絞り込み。押すと、投稿者を探して選ぶモーダルを開く。value はユーザーネーム */
export default function UploaderFilter({value, onChange}) {
    const {t} = useI18n();
    const {showError} = useError();
    const [uploaders, setUploaders] = useState([]);
    const [isLoading, setIsLoading] = useState(true);
    const [isModalOpen, setIsModalOpen] = useState(false);

    useEffect(() => {
        let ignore = false;

        getUploaders()
            .then((data) => !ignore && setUploaders(data))
            .catch((error) => !ignore && showError(getFriendlyErrorMessage(error)))
            .finally(() => !ignore && setIsLoading(false));

        return () => {
            ignore = true;
        };
    }, [showError]);

    const handleSelect = (username) => {
        onChange(username);
        setIsModalOpen(false);
    };

    // プロフィールから開いたときなど、一覧にない人で絞り込んでいる場合はユーザーネームを表示する
    const selected = uploaders.find(({username}) => username === value);
    const selectedLabel = selected ? `${selected.displayName} (${value})` : value;

    return (
        <div className={styles.field}>
            <span aria-hidden="true">{t("files.field.uploader")}</span>
            <div className={styles.control}>
                <button
                    type="button"
                    className={styles.trigger}
                    aria-label={`${t("files.field.uploader")}: ${selectedLabel || t("files.allUploaders")}`}
                    aria-haspopup="dialog"
                    onClick={() => setIsModalOpen(true)}
                >
                    <span className={styles.value}>{selectedLabel || t("files.allUploaders")}</span>
                    {!value && <i className="bi bi-chevron-right" aria-hidden="true"></i>}
                </button>
                {value && (
                    <button
                        type="button"
                        className={styles.clear}
                        aria-label={t("files.clearUploader")}
                        onClick={() => onChange("")}
                    >
                        <i className="bi bi-x-lg"></i>
                    </button>
                )}
            </div>

            {isModalOpen && (
                <UploaderModal
                    uploaders={uploaders}
                    isLoading={isLoading}
                    value={value}
                    onSelect={handleSelect}
                    onClose={() => setIsModalOpen(false)}
                />
            )}
        </div>
    );
}
