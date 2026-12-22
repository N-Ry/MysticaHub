import {useState} from "react";
import {createPortal} from "react-dom";
import {CancelButton, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {Modal} from "../../../../components/common/Modal/Modals.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {formatVersion} from "../../../../utils/fileManager.js";
import styles from "./VersionCandidateModal.module.css";

const SEPARATE = "separate";

/**
 * 新しくアップロードするファイルが、既存のファイルの新しい版かどうかを確かめるモーダル。
 * onChoose には、選んだ候補（別のファイルとして保存するなら null）を渡す。
 * アップロード欄は開閉のための枠の中にあるため、枠に隠れないよう body 直下に出す
 */
export default function VersionCandidateModal({name, candidates, getNextVersion, isSaving, onChoose, onCancel}) {
    const {t} = useI18n();
    const [selected, setSelected] = useState(String(candidates[0].id));

    const handleSubmit = (event) => {
        event.preventDefault();
        onChoose(selected === SEPARATE ? null : candidates.find(({id}) => String(id) === selected));
    };

    return createPortal(
        <Modal
            isOpen
            title={t("upload.candidates.title")}
            icon="bi-files"
            onClose={isSaving ? undefined : onCancel}
            closeOnEscape={!isSaving}
            footer={(
                <>
                    <CancelButton onClick={onCancel} disabled={isSaving}>{t("common.cancel")}</CancelButton>
                    <SubmitButton form="version-candidate-form" disabled={isSaving}>
                        {isSaving ? t("upload.uploading") : t("upload.candidates.submit")}
                    </SubmitButton>
                </>
            )}
        >
            <form id="version-candidate-form" className={styles.form} onSubmit={handleSubmit}>
                <p className={styles.message}>{t("upload.candidates.message", {name})}</p>

                <fieldset className={styles.options}>
                    <legend className={styles.legend}>{t("upload.candidates.choose")}</legend>
                    {candidates.map((candidate) => (
                        <label key={candidate.id} className={styles.option}>
                            <input
                                type="radio"
                                name="candidate"
                                value={candidate.id}
                                checked={selected === String(candidate.id)}
                                onChange={(event) => setSelected(event.target.value)}
                                disabled={isSaving}
                            />
                            <span className={styles.optionBody}>
                                <span className={styles.optionTitle}>
                                    {t("upload.candidates.asVersion", {name: candidate.name})}
                                </span>
                                <span className={styles.optionMeta}>
                                    {candidate.version == null ? t("common.notSet") : formatVersion(candidate.version)}
                                    {" → "}
                                    {formatVersion(getNextVersion(candidate))}
                                    {" · "}
                                    {candidate.projectName || t("common.notSet")}
                                    {" · "}
                                    {candidate.user?.displayName ?? t("common.unknown")}
                                </span>
                            </span>
                        </label>
                    ))}
                    <label className={styles.option}>
                        <input
                            type="radio"
                            name="candidate"
                            value={SEPARATE}
                            checked={selected === SEPARATE}
                            onChange={(event) => setSelected(event.target.value)}
                            disabled={isSaving}
                        />
                        <span className={styles.optionBody}>
                            <span className={styles.optionTitle}>{t("upload.candidates.separate")}</span>
                            <span className={styles.optionMeta}>{t("upload.candidates.separateHint")}</span>
                        </span>
                    </label>
                </fieldset>

                {selected !== SEPARATE && <p className={styles.hint}>{t("files.versions.inheritHint")}</p>}
            </form>
        </Modal>,
        document.body
    );
}
