import {useEffect, useState} from "react";
import {getFiles} from "../../../../../../api/fileApi.js";
import Badge from "../../../../../../components/common/Badge/Badge.jsx";
import {Button} from "../../../../../../components/common/Buttons/Buttons.jsx";
import FilterBar, {FilterSelect} from "../../../../../../components/common/Form/FilterBar/FilterBar.jsx";
import {useAuth} from "../../../../../../context/AuthContext.jsx";
import {useI18n} from "../../../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../../../utils/errorHandler.js";
import {formatVersion} from "../../../../../../utils/fileManager.js";
import {getMissingTags, isExtensionAllowed} from "../../../../../../utils/roadmap.js";
import FileProblems from "../FileProblems/FileProblems.jsx";
import styles from "./FilePicker.module.css";

const PAGE_SIZE = 20;

/** アップロード済みのファイルから成果物を選ぶ。続けて選べるよう、選んでも閉じない */
export default function FilePicker({node, isSubmitting, onAdd}) {
    const {t, locale} = useI18n();
    const {user} = useAuth();
    const username = user?.username ?? "";
    const [query, setQuery] = useState({keyword: "", uploader: username, page: 1});
    const [result, setResult] = useState(null); // 読み込み中は null
    const [errorMessage, setErrorMessage] = useState(null);

    useEffect(() => {
        let ignore = false;

        getFiles(query.page, PAGE_SIZE, query.keyword, {uploader: query.uploader})
            .then((data) => {
                if (ignore) return;

                setResult(data);
                setErrorMessage(null);
            })
            .catch((error) => {
                if (!ignore) setErrorMessage(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [query]);

    const changeQuery = (changes) => setQuery((current) => ({...current, page: 1, ...changes}));

    const addedIds = new Set(node.deliverables.map(({fileId}) => fileId));
    const files = errorMessage ? [] : result?.content ?? [];
    const totalPages = result?.totalPages ?? 0;

    const getMessage = () => {
        if (errorMessage) return errorMessage;
        return t(result ? "roadmap.noFiles" : "common.loading");
    };

    return (
        <>
            <FilterBar placeholder={t("roadmap.searchFile")} onSearch={(keyword) => changeQuery({keyword})}>
                {username && (
                    <FilterSelect
                        label={t("roadmap.fileScope")}
                        value={query.uploader}
                        onChange={(uploader) => changeQuery({uploader})}
                        options={[
                            {value: username, label: t("roadmap.ownFiles")},
                            {value: "", label: t("roadmap.allFiles")},
                        ]}
                    />
                )}
            </FilterBar>

            <div className={styles.results}>
                {files.length === 0 && (
                    <p className={styles.empty} role={errorMessage ? "alert" : "status"}>{getMessage()}</p>
                )}
                {files.map((file) => (
                    <div key={file.id} className={styles.file}>
                        <div className={styles.information}>
                            <span className={styles.name} title={file.name}>{file.name}</span>
                            <span className={styles.details}>
                                {[
                                    file.version != null && formatVersion(file.version),
                                    file.user?.displayName,
                                    new Date(file.uploadedAt).toLocaleDateString(locale),
                                ].filter(Boolean).join(" · ")}
                            </span>
                            <FileProblems
                                node={node}
                                missingTags={getMissingTags(file, node.requiredTags)}
                                extensionAllowed={isExtensionAllowed(file.name, node.allowedExtensions)}
                            />
                        </div>
                        {!file.isPublic && <Badge variant="warning">{t("roadmap.privateBadge")}</Badge>}
                        {addedIds.has(file.id) ? <Badge variant="neutral">{t("roadmap.selected")}</Badge> : (
                            <Button
                                variant="secondary"
                                size="sm"
                                disabled={isSubmitting}
                                aria-label={`${t("roadmap.select")}: ${file.name}`}
                                onClick={() => onAdd(node, file)}
                            >
                                {t("roadmap.select")}
                            </Button>
                        )}
                    </div>
                ))}
            </div>

            <div className={styles.footer}>
                <p>{t("roadmap.privateNote")}</p>
                {totalPages > 1 && (
                    <div className={styles.paging}>
                        <Button
                            variant="ghost"
                            size="sm"
                            aria-label={t("table.previous")}
                            disabled={query.page === 1}
                            onClick={() => changeQuery({page: query.page - 1})}
                        >
                            <i className="bi bi-chevron-left"></i>
                        </Button>
                        {query.page} / {totalPages}
                        <Button
                            variant="ghost"
                            size="sm"
                            aria-label={t("table.next")}
                            disabled={query.page >= totalPages}
                            onClick={() => changeQuery({page: query.page + 1})}
                        >
                            <i className="bi bi-chevron-right"></i>
                        </Button>
                    </div>
                )}
            </div>
        </>
    );
}
