import {useEffect, useState} from "react";
import styles from "./EditForm.module.css";
import FileIcon from "../../../../components/common/File/FileIcon/FileIcon.jsx";
import SelectProjectField from "../../../projects/components/SelectProjectField/SelectProjectField.jsx";
import MultiSelectForm from "../../../../components/common/Form/MultiSelectForm/MultiSelectForm.jsx";

const INITIAL_TAG_OPTIONS = [
    { value: 'model', label: 'Model' },
    { value: 'animation', label: 'Animation' },
    { value: 'texture', label: 'Texture' },
];

export default function EditForm({children, file, value, onPropertyChange}) {
    const [previewUrl, setPreviewUrl] = useState(null);
    const [majorVersion, setMajorVersion] = useState(1);
    const [minorVersion, setMinorVersion] = useState(0);

    const [project, setProject] = useState({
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

    const handleTagChange = (newValue) => {
        changeProperty("tags", newValue || []);
    };

    const handleTagCreate = (inputValue) => {
        const newOption = { value: inputValue.toLowerCase(), label: inputValue };

        changeProperty("tags", [...value.tags, newOption]);
    };

    const is3DModel = (file) => {
        if (!file) return false;
        const fileName = file.name.toLowerCase();
        return fileName.endsWith('.gltf') || fileName.endsWith('.glb') ||
            file.type === 'model/gltf+json' || file.type === 'model/gltf-binary';
    };

    // onFileLoaded
    useEffect(() => {
        if (!file) {
            // eslint-disable-next-line react-hooks/set-state-in-effect
            setPreviewUrl(null);
            return;
        }

        changeProperty("name", file.name)

        if (file.type.startsWith('image/') || file.type === 'application/pdf' || is3DModel(file)) {
            const objectUrl = URL.createObjectURL(file);
            setPreviewUrl(objectUrl);
            return () => URL.revokeObjectURL(objectUrl);
        } else {
            setPreviewUrl(null);
        }
    }, [file]);

    return (
        <div className={styles.editForm}>
            <div className={styles.header}>
                <h3>File Configuration</h3>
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
                        {previewUrl ? (
                            is3DModel(file) ? (
                                <model-viewer
                                    src={previewUrl}
                                    auto-rotate
                                    camera-controls
                                    style={{ width: '100%', height: '400px', backgroundColor: '#f0f0f0' }}>
                                </model-viewer>
                            ) : file.type.startsWith('image/') ? (
                                <img
                                    src={previewUrl}
                                    alt="Preview"
                                    className={styles.previewImage}
                                />
                            ) : file.type === 'application/pdf' ? (
                                <iframe
                                    src={`${previewUrl}#toolbar=0`}
                                    title="PDF Preview"
                                    className={styles.previewPdf}
                                />
                            ) : (
                                <div className={styles.previewUnsupported}>
                                    <FileIcon mimeType={file} />
                                    <p>プレビュー非対応のファイルです</p>
                                </div>
                            )
                        ) : (
                            <div className={styles.previewLoading}>
                                Loading...
                            </div>
                        )}
                    </div>
                </div>

                <div className={styles.formWrapper}>
                    <div className={styles.divider}>
                        <span>File Settings</span>
                    </div>

                    <div className={styles.form}>
                        <label>File Name</label>
                        <input
                            type="text"
                            name="name"
                            value={value.name}
                            onChange={handlePropertyChange}
                            className={styles.control}
                        />
                    </div>

                    <SelectProjectField
                        onSelect={setProject}
                        value={project.name}
                    >
                        Project
                    </SelectProjectField>

                    <MultiSelectForm
                        initialOptions={INITIAL_TAG_OPTIONS}
                        value={value.tags}
                        onChange={handleTagChange}
                        onCreateOption={handleTagCreate}
                        placeholder={"タグを選択、または入力して作成..."}
                        noOptionsMessage={() => "タグが見つかりません"}
                    >
                        Tags
                    </MultiSelectForm>

                    <div className={styles.form}>
                        <label>
                            Version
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
                        <span>Publish Settings</span>
                    </div>

                    <div className={styles.form}>
                        <label>Visibility Settings</label>
                        <select
                            name="isPublic"
                            value={value.isPublic}
                            onChange={handlePropertyChange}
                            className={styles.control}
                        >
                            <option value="true">Public - 全体公開</option>
                            <option value="false">Private - 非公開</option>
                        </select>
                    </div>

                    <div className={styles.form}>
                        <label>Comment</label>
                        <textarea
                            name="comment"
                            rows="3"
                            placeholder="ファイルに関するメモや説明を入力"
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
