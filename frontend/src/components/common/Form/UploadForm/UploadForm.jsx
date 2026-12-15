import styles from "./UploadForm.module.css"

import {useState} from "react";
import {useI18n} from "../../../../i18n/index.js";

export default function UploadForm({onFileSelected, validator, hint, accept}) {
    const {t} = useI18n();
    const [isDragging, setIsDragging] = useState(false);

    const handleDrop = (event) => {
        event.preventDefault();
        setIsDragging(false);
        if (event.dataTransfer.files && event.dataTransfer.files.length > 0) {
            const file = event.dataTransfer.files[0];

            if (validator(file)) {
                onFileSelected(file);
            }
        }
    };

    const handleFileChange = (event) => {
        if (event.target.files && event.target.files.length > 0) {
            const file = event.target.files[0];

            if (validator(file)) {
                onFileSelected(file);
            } else {
                event.target.value = '';
            }
        }
    };

    return (
        <div
            className={`
                ${styles.dropzone} 
                ${isDragging ? styles.dragging : ''} 
            `}
            onDragOver={(e) => { e.preventDefault(); setIsDragging(true); }}
            onDragLeave={() => setIsDragging(false)}
            onDrop={handleDrop}
        >
            <i className={`${styles.icon} bi bi-cloud-arrow-up`}></i>
            <p>
                {t("upload.dropHere")}
                <br/>{t("upload.orClick")}
            </p>
            <p className={styles.hint}>
                {hint}
            </p>
            <input
                type="file"
                className={styles.hiddenInput}
                accept={accept}
                onChange={handleFileChange}
            />
        </div>
    )
}
