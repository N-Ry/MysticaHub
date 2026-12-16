import {useEffect, useState} from "react";
import {Link} from "react-router-dom";
import {getFiles} from "../../../../api/fileApi.js";
import Card from "../../../../components/common/Card/Card.jsx";
import FileIcon from "../../../../components/common/File/FileIcon/FileIcon.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatBytes} from "../../../../utils/fileManager.js";
import styles from "./RecentFiles.module.css";

const FILE_COUNT = 5;

export default function RecentFiles() {
    const {t, locale} = useI18n();
    const [files, setFiles] = useState(null);
    const [failed, setFailed] = useState(false);

    useEffect(() => {
        let ignore = false;

        getFiles(1, FILE_COUNT, "", {})
            .then((data) => {
                if (!ignore) setFiles(data.content);
            })
            .catch(() => {
                if (!ignore) setFailed(true);
            });

        return () => {
            ignore = true;
        };
    }, []);

    const renderBody = () => {
        if (failed) return <p className={styles.note}>{t("dashboard.filesUnavailable")}</p>;
        if (!files) return <p className={styles.note}>{t("common.loading")}</p>;
        if (files.length === 0) return <p className={styles.note}>{t("dashboard.filesEmpty")}</p>;

        return (
            <ul className={styles.list}>
                {files.map((file) => (
                    <li key={file.id}>
                        <Link to={`/files/${file.id}`} className={styles.row}>
                            <span className={styles.icon}>
                                <FileIcon mimeType={file.mimeType}/>
                            </span>
                            <span className={styles.info}>
                                <span className={styles.name} title={file.name}>{file.name}</span>
                                <span className={styles.meta}>
                                    {file.user?.displayName ?? t("common.unknown")} · {formatBytes(file.size, 1)}
                                </span>
                            </span>
                            <span className={styles.date}>
                                {new Date(file.uploadedAt).toLocaleDateString(locale)}
                            </span>
                        </Link>
                    </li>
                ))}
            </ul>
        );
    };

    return (
        <Card
            title={t("dashboard.recentFiles")}
            description={t("dashboard.recentFilesDescription")}
            padded={false}
            actions={<Link to="/files" className={styles.link}>{t("common.viewAll")}</Link>}
        >
            {renderBody()}
        </Card>
    );
}
