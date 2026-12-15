import {useEffect, useState} from "react";
import {downloadFile} from "../../../../api/fileApi.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {getPreviewType, readText} from "../../../../utils/fileType.js";
import FileIcon from "../../../../components/common/File/FileIcon/FileIcon.jsx";
import TextViewer from "../../../../components/common/File/TextViewer/TextViewer.jsx";
import styles from "./FilePreview.module.css";
import {useI18n} from "../../../../i18n/index.js";

/** 高さは親要素に合わせる。種類や読み込み状態によって枠の大きさは変わらない */
export default function FilePreview({file}) {
    return (
        <div className={styles.stage}>
            <PreviewBody file={file}/>
        </div>
    );
}

function PreviewBody({file}) {
    const {t} = useI18n();
    const preview = getPreviewType(file);

    if (!preview) {
        return <PreviewMessage file={file}>{t("files.previewUnsupported")}</PreviewMessage>;
    }

    // 名前の変更で種類が変わった場合は、key で状態をリセットして読み込み直す
    return <PreviewContent key={preview.mimeType} file={file} kind={preview.kind} mimeType={preview.mimeType}/>;
}

function PreviewContent({file, kind, mimeType}) {
    const {t} = useI18n();
    // テキストは本文、それ以外は表示用の URL
    const [content, setContent] = useState(null);
    const [errorMessage, setErrorMessage] = useState(null);

    useEffect(() => {
        const controller = new AbortController();
        let objectUrl = null;

        async function load() {
            try {
                const blob = await downloadFile(file.id, controller.signal);
                const text = kind === "text" ? await readText(blob) : null;

                if (controller.signal.aborted) return;

                if (kind !== "text") {
                    // API は octet-stream で返すため、表示用の MIME タイプを付け直す
                    objectUrl = URL.createObjectURL(new Blob([blob], {type: mimeType}));
                }
                setContent(text ?? objectUrl);
            } catch (error) {
                if (!controller.signal.aborted) {
                    setErrorMessage(getFriendlyErrorMessage(error));
                }
            }
        }

        load();

        return () => {
            controller.abort();
            if (objectUrl) URL.revokeObjectURL(objectUrl);
        };
    }, [file.id, kind, mimeType]);

    if (errorMessage) {
        return (
            <PreviewMessage file={file} reason={errorMessage}>
                {t("files.previewFailed")}
            </PreviewMessage>
        );
    }

    if (content === null) {
        return (
            <div className={styles.message} role="status">
                <p>{t("common.loading")}</p>
            </div>
        );
    }

    switch (kind) {
        case "image":
            return <img src={content} alt={file.name} className={styles.image}/>;
        case "pdf":
            return <iframe src={content} title={file.name} className={styles.frame}/>;
        case "text":
            return (
                <div className={`${styles.frame} ${styles.editor}`}>
                    <TextViewer fileName={file.name} text={content}/>
                </div>
            );
        default:
            return (
                <model-viewer
                    src={content}
                    alt={file.name}
                    auto-rotate
                    camera-controls
                    class={styles.frame}
                ></model-viewer>
            );
    }
}

function PreviewMessage({file, reason, children}) {
    return (
        <div className={styles.message}>
            <FileIcon mimeType={file.mimeType}/>
            <p>{children}</p>
            {reason && <p className={styles.reason}>{reason}</p>}
        </div>
    );
}
