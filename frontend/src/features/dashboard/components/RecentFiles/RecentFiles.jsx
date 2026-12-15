import Card from "../../../../components/common/Card/Card.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import styles from "./RecentFiles.module.css";
import {useI18n} from "../../../../i18n/index.js";

// TODO: API から取得する（現在はダミーデータ）
const RECENT_FILES = [
    {id: 1, name: "Project Specification.pdf", type: "PDF", size: "2.4 MB", modified: "Today, 14:32", icon: "bi-file-earmark-pdf"},
    {id: 2, name: "Dashboard Design.fig", type: "FIG", size: "8.1 MB", modified: "Today, 11:20", icon: "bi-file-earmark-image"},
    {id: 3, name: "User Data.xlsx", type: "XLSX", size: "1.2 MB", modified: "Yesterday", icon: "bi-file-earmark-spreadsheet"},
    {id: 4, name: "Application.java", type: "JAVA", size: "18 KB", modified: "Aug 28", icon: "bi-file-earmark-code"},
    {id: 5, name: "Application.java", type: "JAVA", size: "18 KB", modified: "Aug 28", icon: "bi-file-earmark-code"},
    {id: 6, name: "Application.java", type: "JAVA", size: "18 KB", modified: "Aug 28", icon: "bi-file-earmark-code"},
];

export default function RecentFiles() {
    const {t} = useI18n();
    return (
        <Card
            title={t("dashboard.recentFiles")}
            description={t("dashboard.recentFilesDescription")}
            padded={false}
            actions={
                <Button variant="ghost" size="sm">
                    {t("common.viewAll")}
                </Button>
            }
        >
            <ul className={styles.list}>
                {RECENT_FILES.map((file) => (
                    <li key={file.id} className={styles.row}>
                        <div className={styles.icon}>
                            <i className={`bi ${file.icon}`}></i>
                        </div>

                        <div className={styles.info}>
                            <div className={styles.name}>
                                {file.name}
                            </div>
                            <div className={styles.meta}>
                                {file.type} · {file.size}
                            </div>
                        </div>

                        <div className={styles.modified}>
                            {file.modified}
                        </div>

                        <button type="button" className={styles.menu} aria-label={t("common.moreActions")}>
                            <i className="bi bi-three-dots-vertical"></i>
                        </button>
                    </li>
                ))}
            </ul>
        </Card>
    );
}
