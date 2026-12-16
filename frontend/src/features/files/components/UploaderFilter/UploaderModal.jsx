import {useState} from "react";
import Badge from "../../../../components/common/Badge/Badge.jsx";
import FilterBar, {FilterSelect} from "../../../../components/common/Form/FilterBar/FilterBar.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import Avatar from "../../../../components/common/User/Avatar/Avatar.jsx";
import {ADDRESS_DOMAIN} from "../../../../utils/username.js";
import {useI18n} from "../../../../i18n/index.js";
import styles from "./UploaderFilter.module.css";

/** 投稿者を名前やロールで探して、1 人選ぶモーダル */
export default function UploaderModal({uploaders, isLoading, value, onSelect, onClose}) {
    const {t} = useI18n();
    const [keyword, setKeyword] = useState("");
    const [role, setRole] = useState("");

    const roles = [...new Set(uploaders.map((uploader) => uploader.role))].sort();
    const matches = uploaders.filter((uploader) =>
        (!role || uploader.role === role)
        && `${uploader.displayName}\n${uploader.username}${ADDRESS_DOMAIN}`.toLowerCase().includes(keyword.toLowerCase())
    );

    const handleClear = () => {
        setKeyword("");
        setRole("");
    };

    return (
        <Modal isOpen title={t("files.selectUploader")} icon="bi-person" onClose={onClose}>
            <FilterBar
                placeholder={t("files.searchUploader")}
                onSearch={setKeyword}
                isFiltered={role !== ""}
                onClear={handleClear}
                count={t("users.count", {count: matches.length})}
            >
                <FilterSelect
                    label={t("users.role")}
                    allLabel={t("users.allRoles")}
                    value={role}
                    onChange={setRole}
                    options={roles.map((name) => ({value: name, label: name}))}
                />
            </FilterBar>

            <div className={styles.results}>
                {matches.length === 0 && (
                    <p className={styles.empty} role="status">
                        {t(isLoading ? "common.loading" : "search.noResults")}
                    </p>
                )}
                {matches.map(({username, displayName, role: roleName}) => (
                    <button
                        key={username}
                        type="button"
                        className={`${styles.person} ${username === value ? styles.selected : ""}`}
                        aria-pressed={username === value}
                        onClick={() => onSelect(username)}
                    >
                        <Avatar>{displayName.charAt(0).toUpperCase()}</Avatar>
                        <span className={styles.names}>
                            <span className={styles.displayName}>{displayName}</span>
                            <span className={styles.address}>{username}{ADDRESS_DOMAIN}</span>
                        </span>
                        <Badge variant="neutral">{roleName}</Badge>
                    </button>
                ))}
            </div>
        </Modal>
    );
}
