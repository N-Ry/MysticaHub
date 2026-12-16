import {useEffect, useState} from "react";
import styles from "./EditForm.module.css";
import FileIcon from "../../../../components/common/File/FileIcon/FileIcon.jsx";
import TextViewer from "../../../../components/common/File/TextViewer/TextViewer.jsx";
import {getPreviewType, readText} from "../../../../utils/fileType.js";
import SelectProjectField from "../../../projects/components/SelectProjectField/SelectProjectField.jsx";
import MultiSelectForm from "../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";
import {useI18n} from "../../../../i18n/index.js";

const INITIAL_TAG_OPTIONS = [
    { value: 'model', labelKey: 'tags.model' },
    { value: 'animation', labelKey: 'tags.animation' },
    { value: 'texture', labelKey: 'tags.texture' },
];

export default function EditForm({children, file, value, initialProject, onPropertyChange}) {
    const {t} = useI18n();
    const [previewUrl, setPreviewUrl] = useState(null);
    const [previewText, setPreviewText] = useState(null);
    const [majorVersion, setMajorVersion] = useState(1);
    const [minorVersion, setMinorVersion] = useState(0);

    const [project, setProject] = useState(initialProject ?? {
        name: '',
        parentId: null,
        createdAt: null,
    });

    const changeProperty = (key, value) => {
        onPropertyChange(key, value);
    }

    const handlePropertyChange = (event) => {
        const { name, value } = event.target;

        changeProperty(name, value);
    };

    const handleMajorVersionChange = (event) => {
        setMajorVersion(event.target.value);

        changeProperty("version", Number(event.target.value * 1000) + Number(minorVersion));
    };

    const handleMinorVersionChange = (event) => {
        setMinorVersion(event.target.value);

        changeProperty("version", Number(majorVersion * 1000) + Number(event.target.value));
    };

    const handleProjectSelect = (selected) => {
        setProject(selected);

        changeProperty("projectId", selected.id);
    };

    const handleTagChange = (newValue) => {
        changeProperty("tags", newValue || []);
    };

    const handleTagCreate = (inputValue) => {
        const newOption = { value: inputValue.toLowerCase(), label: inputValue };

        changeProperty("tags", [...value.tags, newOption]);
    };

    const preview = file ? getPreviewType({name: file.name, mimeType: file.type}) : null;

    // onFileLoaded
    useEffect(() => {
        if (!file) {
            // eslint-disable-next-line react-hooks/set-state-in-effect
            setPreviewUrl(null);
            return;
        }

        changeProperty("name", file.name)

        if (preview?.kind === "text") {
            let isCurrent = true;
            readText(file).then((text) => {
                if (isCurrent) setPreviewText(text);
            }).catch(() => {
                if (isCurrent) setPreviewText(t("files.readFailed"));
            });
            return () => {
                isCurrent = false;
            };
        }

        if (preview) {
            const objectUrl = URL.createObjectURL(new Blob([file], {type: preview.mimeType}));
            setPreviewUrl(objectUrl);
            return () => URL.revokeObjectURL(objectUrl);
        }

        setPreviewUrl(null);
    }, [file]);

    return (
        <div className={styles.editForm}>
            <div className={styles.header}>
                <h3>{t("upload.configuration")}</h3>
            </div>

            <div className={styles.body}>
                <div className={styles.infoWrapper}>
                    <div className={styles.infoPane}>
                        <FileIcon mimeType={file} />
                        <span className={styles.filename}>
                            {file.name}
                        </span>
                        <span className={styles.filesize}>
                            ({(file.size / 1024 / 1024).toFixed(2)} MB)
                        </span>
                    </div>
                    <div className={styles.previewPane}>
                        {previewText !== null ? (
                            <div className={styles.previewText}>
                                <TextViewer fileName={file.name} text={previewText}/>
                            </div>
                        ) : previewUrl ? (
                            preview?.kind === "model" ? (
                                <model-viewer
                                    src={previewUrl}
                                    auto-rotate
                                    camera-controls
                                    style={{ width: '100%', height: '400px', backgroundColor: 'var(--surface-muted)' }}>
                                </model-viewer>
                            ) : preview?.kind === "image" ? (
                                <img
                                    src={previewUrl}
                                    alt="Preview"
                                    className={styles.previewImage}
                                />
                            ) : preview?.kind === "pdf" ? (
                                <iframe
                                    src={`${previewUrl}#toolbar=0`}
                                    title="PDF Preview"
                                    className={styles.previewPdf}
                                />
                            ) : (
                                <div className={styles.previewUnsupported}>
                                    <FileIcon mimeType={file} />
                                    <p>{t("files.previewUnsupported")}</p>
                                </div>
                            )
                        ) : (
                            <div className={styles.previewLoading}>
                                {t("common.loading")}
                            </div>
                        )}
                    </div>
                </div>

                <div className={styles.formWrapper}>
                    <div className={styles.divider}>
                        <span>{t("upload.fileSettings")}</span>
                    </div>

                    <div className={styles.form}>
                        <label>{t("files.field.name")}</label>
                        <input
                            type="text"
                            name="name"
                            value={value.name}
                            onChange={handlePropertyChange}
                            className={styles.control}
                        />
                    </div>

                    <SelectProjectField
                        onSelect={handleProjectSelect}
                        value={project.name}
                    >
                        {t("files.field.project")}
                    </SelectProjectField>

                    <MultiSelectForm
                        initialOptions={INITIAL_TAG_OPTIONS.map(({value, labelKey}) => ({value, label: t(labelKey)}))}
                        value={value.tags}
                        onChange={handleTagChange}
                        onCreateOption={handleTagCreate}
                        placeholder={t("tags.placeholder")}
                        noOptionsMessage={() => t("tags.notFound")}
                    >
                        {t("files.field.tags")}
                    </MultiSelectForm>

                    <div className={styles.form}>
                        <label>
                            {t("files.field.version")}
                        </label>
                        <div className={styles.versionInputContainer}>
                            <span className={styles.versionPrefix}>
                                    ver.
                            </span>
                            <div className={styles.versionField}>
                                <span className={styles.versionHint}>
                                    major
                                </span>
                                <input
                                    type="number"
                                    name="majorVersion"
                                    className={styles.versionInput}
                                    value={Number(majorVersion)}
                                    onChange={handleMajorVersionChange}
                                    max="999"
                                    min="1"
                                    placeholder="1"
                                />
                            </div>

                            <span className={styles.versionDot}>.</span>

                            <div className={styles.versionField}>
                                <span className={styles.versionHint}>
                                    minor
                                </span>
                                <input
                                    type="number"
                                    name="minorVersion"
                                    className={styles.versionInput}
                                    value={Number(minorVersion)}
                                    onChange={handleMinorVersionChange}
                                    max="999"
                                    min="0"
                                    placeholder="0"
                                />
                            </div>
                        </div>
                    </div>

                    <div className={styles.divider}>
                        <span>{t("upload.publishSettings")}</span>
                    </div>

                    <div className={styles.form}>
                        <label>{t("files.field.visibility")}</label>
                        <select
                            name="isPublic"
                            value={value.isPublic}
                            onChange={handlePropertyChange}
                            className={styles.control}
                        >
                            <option value="true">{t("files.field.public")}</option>
                            <option value="false">{t("files.field.private")}</option>
                        </select>
                    </div>

                    <div className={styles.form}>
                        <label>{t("files.field.comment")}</label>
                        <textarea
                            name="comment"
                            rows="3"
                            placeholder={t("files.field.commentPlaceholder")}
                            value={value.comment}
                            onChange={handlePropertyChange}
                            className={styles.control}>
                        </textarea>
                    </div>
                </div>
            </div>
            <div>
                {children}
            </div>
        </div>
    )
}
