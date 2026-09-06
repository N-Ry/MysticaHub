import styles from "./FileInfo.module.css";
import FileIcon from "../FileIcon/FileIcon.jsx";

export default function FileInfo({file}) {
    const formatBytes = (bytes) => {
        if (!bytes) return '0 Bytes';
        const k = 1024;
        const sizes = ['Bytes', 'KB', 'MB', 'GB'];
        const i = Math.floor(Math.log(bytes) / Math.log(k));
        return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
    };

    return (
        <div className={styles.row}>
            <div className={styles.icon}>
                <FileIcon mimeType={file.mimeType} />
            </div>

            <div className={styles.info}>
                <div className={styles.name}>
                    {file.name}
                </div>
                <div className={styles.meta}>
                    {file.mimeType} · {formatBytes(file.size)}
                </div>
            </div>
        </div>
    )
}
