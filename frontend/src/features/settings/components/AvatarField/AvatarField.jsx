import {useRef, useState} from "react";
import {deleteAvatar, updateAvatar} from "../../../../api/profileApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Avatar from "../../../../components/common/User/Avatar/Avatar.jsx";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {createAvatarImage} from "../../../../utils/avatarImage.js";
import {getAccountErrorMessage} from "../../../../utils/username.js";
import styles from "./AvatarField.module.css";

/** 自分のアイコンの変更。画像を選ぶとすぐに反映する */
export default function AvatarField() {
    const {t} = useI18n();
    const {user, updateUser} = useAuth();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const inputRef = useRef(null);
    const [isSaving, setIsSaving] = useState(false);

    const save = async (action, message) => {
        setIsSaving(true);
        try {
            const avatarUrl = await action();
            updateUser((current) => ({...current, avatarUrl}));
            showSuccess(message);
        } catch (error) {
            showError(getAccountErrorMessage(error));
        } finally {
            setIsSaving(false);
        }
    };

    const handleSelect = (event) => {
        const file = event.target.files[0];
        event.target.value = ""; // 同じファイルを選び直しても反応するように
        if (!file) return;

        save(async () => (await updateAvatar(await createAvatarImage(file))).avatarUrl, t("settings.avatarSaved"));
    };

    const handleRemove = () => save(async () => {
        await deleteAvatar();
        return null;
    }, t("settings.avatarRemoved"));

    return (
        <div className={styles.field}>
            <Avatar url={user.avatarUrl} className={styles.avatar}>{user.displayName.charAt(0).toUpperCase()}</Avatar>
            <div>
                <span className={styles.label}>{t("settings.avatar")}</span>
                <div className={styles.buttons}>
                    <Button variant="secondary" size="sm" disabled={isSaving} onClick={() => inputRef.current.click()}>
                        <i className="bi bi-upload"></i>{" "}
                        {isSaving ? t("common.saving") : t("settings.avatarUpload")}
                    </Button>
                    {user.avatarUrl && (
                        <Button variant="ghost" size="sm" disabled={isSaving} onClick={handleRemove}>
                            {t("settings.avatarRemove")}
                        </Button>
                    )}
                </div>
                <p className={styles.hint}>{t("settings.avatarHint")}</p>
                <input
                    ref={inputRef}
                    type="file"
                    accept="image/png,image/jpeg,image/webp,image/gif"
                    aria-label={t("settings.avatarUpload")}
                    hidden
                    onChange={handleSelect}
                />
            </div>
        </div>
    );
}
