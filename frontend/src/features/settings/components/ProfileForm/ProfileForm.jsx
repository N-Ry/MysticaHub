import {useState} from "react";
import {updateDisplayName} from "../../../../api/authApi.js";
import {SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getAccountErrorMessage, MAX_DISPLAY_NAME_LENGTH} from "../../../../utils/username.js";
import styles from "./ProfileForm.module.css";

/** 自分の表示名の変更。アドレスは変更できないため、確認用に表示するだけ */
export default function ProfileForm() {
    const {t} = useI18n();
    const {user, updateUser} = useAuth();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [displayName, setDisplayName] = useState(user.displayName);
    const [isSaving, setIsSaving] = useState(false);

    const trimmed = displayName.trim();

    const handleSubmit = async (event) => {
        event.preventDefault();
        setIsSaving(true);
        try {
            const updated = await updateDisplayName(trimmed);
            updateUser(updated);
            setDisplayName(updated.displayName);
            showSuccess(t("settings.displayNameSaved"));
        } catch (error) {
            showError(getAccountErrorMessage(error));
        } finally {
            setIsSaving(false);
        }
    };

    return (
        <form onSubmit={handleSubmit}>
            <label className={styles.label} htmlFor="display-name">{t("auth.displayName")}</label>
            <div className={styles.row}>
                <input
                    id="display-name"
                    className={styles.input}
                    type="text"
                    value={displayName}
                    onChange={(event) => setDisplayName(event.target.value)}
                    maxLength={MAX_DISPLAY_NAME_LENGTH}
                    aria-describedby="display-name-hint"
                    required
                />
                <SubmitButton disabled={isSaving || trimmed === "" || trimmed === user.displayName}>
                    {isSaving ? t("common.saving") : t("common.save")}
                </SubmitButton>
            </div>
            <p id="display-name-hint" className={styles.hint}>{t("settings.displayNameHint")}</p>

            <div className={styles.address}>
                <span className={styles.label}>{t("settings.address")}</span>
                <span>{user.address}</span>
            </div>
        </form>
    );
}
