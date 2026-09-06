import styles from "./UploadForm.module.css"

import {useState} from "react";

export default function UploadForm({onFileSelected, validator, isError, hint}) {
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
                ${isError ? 'has-error' : ''}
            `}
            onDragOver={(e) => { e.preventDefault(); setIsDragging(true); }}
            onDragLeave={() => setIsDragging(false)}
            onDrop={handleDrop}
        >
            <i className={`${styles.icon} bi bi-cloud-arrow-up`}></i>
            <p>
                ファイルをドラッグ＆ドロップするか、
                <br/>クリックして選択してください
            </p>
            <p className={styles.hint}>
                {hint}
            </p>
            <input
                type="file"
                className={styles.hiddenInput}
                accept="image/jpeg, image/png, image/gif, image/webp, application/pdf, .gltf, .glb"
                onChange={handleFileChange}
            />
        </div>
    )
}
