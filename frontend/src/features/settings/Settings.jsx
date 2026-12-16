import Page from "../../components/layouts/Page/Page.jsx";
import Card from "../../components/common/Card/Card.jsx";
import {LANGUAGES, useI18n} from "../../i18n/index.js";
import {THEMES, useTheme} from "../../utils/theme.js";
import AvatarField from "./components/AvatarField/AvatarField.jsx";
import ProfileForm from "./components/ProfileForm/ProfileForm.jsx";
import PublicProfileForm from "./components/PublicProfileForm/PublicProfileForm.jsx";
import styles from "./Settings.module.css";

const THEME_ICONS = {
    system: "bi-circle-half",
    light: "bi-sun",
    dark: "bi-moon-stars",
};

export default function Settings() {
    const {t, language, setLanguage} = useI18n();
    const {theme, setTheme} = useTheme();

    return (
        <Page title={t("settings.title")} subtitle={t("settings.subtitle")}>
            <div className={styles.cards}>
                <Card title={t("settings.profile")} description={t("settings.profileDescription")}>
                    <AvatarField/>
                    <ProfileForm/>
                </Card>

                <Card title={t("settings.publicProfile")} description={t("settings.publicProfileDescription")}>
                    <PublicProfileForm/>
                </Card>

                <Card title={t("settings.appearance")} description={t("settings.savedInBrowser")}>
                    <OptionGroup
                        name="theme"
                        label={t("settings.theme")}
                        value={theme}
                        onChange={setTheme}
                        options={THEMES.map((value) => ({
                            value,
                            label: t(`settings.themes.${value}`),
                            icon: THEME_ICONS[value],
                        }))}
                    />
                    <OptionGroup
                        name="language"
                        label={t("settings.language")}
                        value={language}
                        onChange={setLanguage}
                        options={LANGUAGES}
                    />
                </Card>
            </div>
        </Page>
    );
}

function OptionGroup({name, label, value, onChange, options}) {
    return (
        <fieldset className={styles.group}>
            <legend className={styles.legend}>{label}</legend>
            <div className={styles.options}>
                {options.map((option) => (
                    <label key={option.value} className={styles.option}>
                        <input
                            type="radio"
                            name={name}
                            value={option.value}
                            checked={option.value === value}
                            onChange={() => onChange(option.value)}
                        />
                        {option.icon && <i className={`bi ${option.icon}`}></i>}
                        {option.label}
                    </label>
                ))}
            </div>
        </fieldset>
    );
}
