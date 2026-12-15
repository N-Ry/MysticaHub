import {useState} from "react";
import {Helmet} from "react-helmet-async";
import {createUsername} from "../../../../api/authApi.js";
import {SubmitButton} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {useAuth} from "../../../../context/AuthContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {ADDRESS_DOMAIN, getAccountErrorMessage, USERNAME_PATTERN} from "../../../../utils/username.js";
import styles from "./UsernameSetup.module.css";

/** ユーザーネームができる前に登録した人に、最初に一度だけ作ってもらう画面 */
export default function UsernameSetup() {
    const {t} = useI18n();
    const {updateUser, logout} = useAuth();
    const [username, setUsername] = useState("");
    const [error, setError] = useState("");
    const [isSaving, setIsSaving] = useState(false);

    const handleSubmit = async (event) => {
        event.preventDefault();
        setIsSaving(true);
        setError("");
        try {
            updateUser(await createUsername(username));
        } catch (error) {
            setError(getAccountErrorMessage(error));
            setIsSaving(false);
        }
    };

    return (
        <main className={styles.page}>
            <Helmet>
                <title>{`${t("username.setupTitle")} | MysticaHub`}</title>
            </Helmet>

            <div className={styles.content}>
                <Card title={t("username.setupTitle")} description={t("username.setupDescription")}>
                    <form onSubmit={handleSubmit}>
                        <label className={styles.label} htmlFor="username">{t("username.label")}</label>
                        <div className={styles.field}>
                            <input
                                id="username"
                                type="text"
                                autoCapitalize="none"
                                autoComplete="off"
                                value={username}
                                onChange={(event) => setUsername(event.target.value.toLowerCase())}
                                pattern={USERNAME_PATTERN}
                                title={t("username.hint")}
                                aria-describedby="username-hint"
                                autoFocus
                                required
                            />
                            <span>{ADDRESS_DOMAIN}</span>
                        </div>
                        <p id="username-hint" className={styles.hint}>{t("username.hint")}</p>
                        {error && <p className={styles.error} role="alert">{error}</p>}

                        <div className={styles.actions}>
                            <button type="button" className={styles.logout} onClick={logout}>{t("topbar.logout")}</button>
                            <SubmitButton disabled={isSaving}>
                                {isSaving ? t("common.saving") : t("username.create")}
                            </SubmitButton>
                        </div>
                    </form>
                </Card>
            </div>
        </main>
    );
}
