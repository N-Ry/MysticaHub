import {useEffect, useState} from "react";
import {getProfile, updateProfile} from "../../../../api/profileApi.js";
import {Button, CloseButton, SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useSuccess} from "../../../../context/SuccessContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import {MAX_LINK_LENGTH, MAX_LINKS, normalizeLink} from "../../../../utils/profileLink.js";
import {getAccountErrorMessage, MAX_BIO_LENGTH, MINECRAFT_NAME_PATTERN} from "../../../../utils/username.js";
import styles from "./PublicProfileForm.module.css";

/** プロフィールページに載せる、任意の項目の変更 */
export default function PublicProfileForm() {
    const {t} = useI18n();
    const {user} = useAuth();
    const {showError} = useError();
    const {showSuccess} = useSuccess();
    const [values, setValues] = useState(null);
    const [loadError, setLoadError] = useState(null);
    const [isSaving, setIsSaving] = useState(false);

    useEffect(() => {
        let ignore = false;

        getProfile(user.username)
            .then(({bio, minecraftName, links, email, emailPublic}) => {
                if (ignore) return;

                setValues({bio: bio ?? "", minecraftName: minecraftName ?? "", links, email, emailPublic});
            })
            .catch((error) => {
                if (!ignore) setLoadError(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [user.username]);

    // 読み込めていないときに保存すると、今の内容を空で上書きしてしまうため、フォームを出さない
    if (!values) {
        return <p className={styles.message} role={loadError ? "alert" : "status"}>{loadError ?? t("common.loading")}</p>;
    }

    const change = (changes) => setValues((current) => ({...current, ...changes}));

    const changeLink = (index, value) => change({links: values.links.map((link, i) => i === index ? value : link)});

    const handleSubmit = async (event) => {
        event.preventDefault();
        setIsSaving(true);
        try {
            const links = values.links.filter((link) => link.trim()).map(normalizeLink);
            await updateProfile({...values, links});
            change({links});
            showSuccess(t("settings.profileSaved"));
        } catch (error) {
            showError(getAccountErrorMessage(error));
        } finally {
            setIsSaving(false);
        }
    };

    return (
        <form className={styles.form} onSubmit={handleSubmit}>
            <div>
                <label className={styles.label} htmlFor="bio">{t("settings.bio")}</label>
                <textarea
                    id="bio"
                    className={styles.input}
                    rows={4}
                    value={values.bio}
                    onChange={(event) => change({bio: event.target.value})}
                    maxLength={MAX_BIO_LENGTH}
                    aria-describedby="bio-hint"
                />
                <p id="bio-hint" className={styles.hint}>{t("settings.bioHint")}</p>
            </div>

            <div>
                <label className={styles.label} htmlFor="minecraft-name">{t("settings.minecraftName")}</label>
                <input
                    id="minecraft-name"
                    className={styles.input}
                    type="text"
                    value={values.minecraftName}
                    onChange={(event) => change({minecraftName: event.target.value})}
                    pattern={MINECRAFT_NAME_PATTERN}
                    maxLength={16}
                    title={t("settings.minecraftNameHint")}
                    autoComplete="off"
                    spellCheck={false}
                    aria-describedby="minecraft-name-hint"
                />
                <p id="minecraft-name-hint" className={styles.hint}>{t("settings.minecraftNameHint")}</p>
            </div>

            <fieldset className={styles.links} aria-describedby="links-hint">
                <legend className={styles.label}>{t("settings.links")}</legend>
                {/* 同じ URL が入力されることもあるため、位置を key にする */}
                {values.links.map((link, index) => (
                    <div key={index} className={styles.linkRow}>
                        <input
                            className={styles.input}
                            type="url"
                            value={link}
                            onChange={(event) => changeLink(index, event.target.value)}
                            pattern="[Hh][Tt][Tt][Pp][Ss]?://.+"
                            maxLength={MAX_LINK_LENGTH}
                            title={t("settings.linksHint")}
                            placeholder="https://"
                            aria-label={t("settings.linkLabel", {number: index + 1})}
                        />
                        <CloseButton
                            label={t("settings.linkRemove", {number: index + 1})}
                            onClick={() => change({links: values.links.filter((_, i) => i !== index)})}
                        />
                    </div>
                ))}
                {values.links.length < MAX_LINKS && (
                    <Button variant="secondary" size="sm" onClick={() => change({links: [...values.links, ""]})}>
                        <i className="bi bi-plus-lg"></i> {t("settings.linkAdd")}
                    </Button>
                )}
                <p id="links-hint" className={styles.hint}>{t("settings.linksHint")}</p>
            </fieldset>

            <div>
                <span className={styles.label}>{t("settings.email")}</span>
                <p className={styles.email}>{values.email}</p>
                <label className={styles.check}>
                    <input
                        type="checkbox"
                        checked={values.emailPublic}
                        onChange={(event) => change({emailPublic: event.target.checked})}
                        aria-describedby="email-public-hint"
                    />
                    {t("settings.emailPublic")}
                </label>
                <p id="email-public-hint" className={styles.hint}>{t("settings.emailPublicHint")}</p>
            </div>

            <div>
                <SubmitButton disabled={isSaving}>{isSaving ? t("common.saving") : t("common.save")}</SubmitButton>
            </div>
        </form>
    );
}
