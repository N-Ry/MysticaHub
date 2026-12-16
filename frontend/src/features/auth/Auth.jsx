import { useState, useEffect } from 'react';
import { useNavigate } from "react-router-dom";
import styles from './Auth.module.css';
import { getFriendlyErrorMessage } from "../../utils/errorHandler.js";
import AuthNotification from "./components/AuthNotification.jsx";
import { Helmet } from "react-helmet-async";
import { useAuth } from "../../context/AuthContext.jsx";
import { register } from "../../api/authApi.js";

import icon from "../../assets/images/icon_login.gif"

import bg1 from "../../assets/images/background1.png";
import bg2 from "../../assets/images/background2.png";
import bg3 from "../../assets/images/background3.png";
import bg4 from "../../assets/images/background4.png";
import bg5 from "../../assets/images/background5.png"
import {LANGUAGES, useI18n} from "../../i18n/index.js";
import {ADDRESS_DOMAIN, getAccountErrorMessage, MAX_DISPLAY_NAME_LENGTH, USERNAME_PATTERN} from "../../utils/username.js";

const IMAGES = [bg1, bg2, bg3, bg4, bg5];

export default function Auth() {
    const {t, language, setLanguage} = useI18n();
    const { login } = useAuth();
    const navigate = useNavigate();
    const [submitting, setSubmitting] = useState(false);

    const [notification, setNotification] = useState({ message: '', type: 'error' });
    const [authMode, setAuthMode] = useState('login'); // 'register' | 'login' | 'forgot' | 'pending'

    const [currentImgIndex, setCurrentImgIndex] = useState(0);

    const [displayName, setDisplayName] = useState("");
    const [username, setUsername] = useState("");
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const [forgotEmail, setForgotEmail] = useState('');
    const [isPasswordVisible, setPasswordVisible] = useState(false);

    const isRightActive = authMode !== 'register';
    const switchMode = (mode) => {
        setAuthMode(mode);
        setPasswordVisible(false);
    };

    async function handleLogin(event) {
        event.preventDefault();
        if (submitting) {
            setNotification({ message: t("auth.busy"), type: 'error' });
            return;
        }

        setSubmitting(true);

        try {
            await login(email, password);
            navigate("/dashboard");

        } catch (error) {
            const errorMessage = error.response?.data?.message || error.message || "";
            const isNotEnabled = error.response?.status === 403 || errorMessage.includes("ACCOUNT_DISABLED");

            if (isNotEnabled) {
                switchMode('pending');
            } else if (errorMessage.includes("ACCOUNT_LOCKED")) {
                setNotification({ message: t("auth.locked"), type: 'error' });
            } else {
                setNotification({ message: t("auth.invalid"), type: 'error' });
            }

        } finally {
            setSubmitting(false);
        }
    }

    async function handleRegister(event) {
        event.preventDefault();

        if (submitting) {
            setNotification({ message: t("auth.busy"), type: 'error' });
            return;
        }

        setSubmitting(true);

        try {
            await register(email, password, displayName, username);
            setNotification({ message: t("auth.registered"), type: 'success' });
            switchMode('pending');
        } catch (error) {
            setNotification({ message: getAccountErrorMessage(error), type: 'error' });
        } finally {
            setSubmitting(false);
        }
    }

    async function handleForgot(event) {
        event.preventDefault();

        if (submitting) {
            setNotification({ message: t("auth.busy"), type: 'error' });
            return;
        }

        setSubmitting(true);
        try {
            setNotification({ message: t("auth.resetSent"), type: 'success' });
            switchMode('login');
        } catch (error) {
            setNotification({ message: getFriendlyErrorMessage(error), type: 'error' });
        } finally {
            setSubmitting(false);
        }
    }

    useEffect(() => {
        const interval = setInterval(() => {
            setCurrentImgIndex((prev) => (prev + 1) % IMAGES.length);
        }, 5000);
        return () => clearInterval(interval);
    }, []);

    return (
        <>
            <Helmet>
                <title>{`${t(`auth.titles.${authMode}`)} | MysticaHub`}</title>
            </Helmet>

            <AuthNotification
                message={notification.message}
                type={notification.type}
                onClose={() => setNotification({ message: '', type: 'error' })}
            />

            <div className={styles.wrapper}>
                <div className={`${styles.container} ${isRightActive ? styles.rightPanelActive : ''}`}>

                    {/* ログイン前は設定画面を開けないため、ここで言語を切り替えられるようにする */}
                    <div className={styles.languageBar}>
                        <div
                            className={styles.languageSwitch}
                            role="group"
                            aria-label={t("settings.language")}
                            style={{
                                "--count": LANGUAGES.length,
                                "--index": LANGUAGES.findIndex(({value}) => value === language),
                            }}
                        >
                            {LANGUAGES.map(({value, label}) => (
                                <button
                                    key={value}
                                    type="button"
                                    lang={value}
                                    className={styles.languageOption}
                                    aria-pressed={language === value}
                                    onClick={() => setLanguage(value)}
                                >
                                    {label}
                                </button>
                            ))}
                        </div>
                    </div>

                    {/* アカウント登録画面 */}
                    <div className={`${styles.formContainer} ${styles.signUpContainer}`}>
                        <div className={styles.formContent}>
                            <div className={styles.mainForm}>
                                <h1 className={styles.title}>
                                    {t("auth.createAccount")}
                                    <span className={styles.dot}>.</span>
                                </h1>
                                <p className={styles.subtitle}>
                                    {t("auth.alreadyMember")}
                                    <button
                                        type="button"
                                        className={styles.textBtn}
                                        onClick={() => switchMode('login')}
                                    >
                                        {t("auth.logIn")}
                                    </button>
                                </p>

                                <form className={styles.form} onSubmit={handleRegister}>
                                    <div className={styles.row}>
                                        <div className={styles.inputGroup}>
                                            <label>{t("auth.displayName")}</label>
                                            <input
                                                type="text"
                                                value={displayName}
                                                onChange={(e) => setDisplayName(e.target.value)}
                                                maxLength={MAX_DISPLAY_NAME_LENGTH}
                                                required
                                            />
                                        </div>
                                    </div>

                                    <div className={styles.inputGroup}>
                                        <label htmlFor="register-username">{t("username.permanentLabel")}</label>
                                        <div className={styles.passwordWrapper}>
                                            <input
                                                id="register-username"
                                                type="text"
                                                autoCapitalize="none"
                                                placeholder="steve"
                                                value={username}
                                                onChange={(e) => setUsername(e.target.value.toLowerCase())}
                                                pattern={USERNAME_PATTERN}
                                                title={t("username.hint")}
                                                required
                                            />
                                            <span>{ADDRESS_DOMAIN}</span>
                                        </div>
                                    </div>

                                    <div className={styles.inputGroup}>
                                        <label>{t("auth.email")}</label>
                                        <input
                                            type="email"
                                            placeholder="you@example.com"
                                            value={email}
                                            onChange={(e) => setEmail(e.target.value)}
                                            required
                                        />
                                    </div>

                                    <div className={`${styles.inputGroup} ${styles.activeInput}`}>
                                        <label>{t("auth.password")}</label>
                                        <div className={styles.passwordWrapper}>
                                            <input
                                                type={isPasswordVisible ? "text" : "password"}
                                                required
                                                value={password}
                                                onChange={(e) => setPassword(e.target.value)}
                                            />
                                            <span className={styles.icon}>
                                                <button
                                                    type="button"
                                                    className={styles.textBtn}
                                                    onClick={() => setPasswordVisible(!isPasswordVisible)} aria-label={t("auth.togglePassword")}
                                                >
                                                    <i className={isPasswordVisible ? "bi bi-eye-slash-fill" : "bi bi-eye-fill"}></i>
                                                </button>
                                            </span>
                                        </div>
                                    </div>

                                    <div className={styles.buttonRow}>
                                        <button type="submit" className={styles.btnPrimary} disabled={submitting}>
                                            {submitting ? t("auth.processing") : t("auth.create")}
                                        </button>
                                    </div>
                                </form>
                            </div>
                        </div>
                    </div>

                    {/* 右側フォーム（ログイン / パスワード忘れ / 保留中 */}
                    <div className={`${styles.formContainer} ${styles.signInContainer}`}>
                        <div className={styles.formContent}>
                            <div className={styles.mainForm}>

                                {/* ログイン画面 */}
                                <div className={`${styles.subView} ${authMode === 'login' ? styles.activeSubView : ''}`}>
                                    {authMode === 'login' && (
                                        <>
                                            <p className={styles.eyebrow}>{t("auth.welcomeBack")}</p>
                                            <h1 className={styles.title}>
                                                {t("auth.loginHeading")}<span className={styles.dot}>.</span>
                                            </h1>
                                            <p className={styles.subtitle}>
                                                {t("auth.noAccount")}{' '}
                                                <button
                                                    type="button"
                                                    className={styles.textBtn}
                                                    onClick={() => switchMode('register')}
                                                >
                                                    {t("auth.signUp")}
                                                </button>
                                            </p>

                                            <form className={styles.form} onSubmit={handleLogin}>
                                                <div className={styles.inputGroup}>
                                                    <label>{t("auth.email")}</label>
                                                    <input
                                                        type="email"
                                                        required
                                                        value={email}
                                                        onChange={(e) => setEmail(e.target.value)}
                                                        placeholder="you@example.com"
                                                    />
                                                </div>

                                                <div className={styles.inputGroup}>
                                                    <label>{t("auth.password")}</label>
                                                    <div className={styles.passwordWrapper}>
                                                        <input
                                                            type={isPasswordVisible ? "text" : "password"}
                                                            required
                                                            value={password}
                                                            onChange={(e) => setPassword(e.target.value)}
                                                        />
                                                        <span className={styles.icon}>
                                                            <button
                                                                type="button"
                                                                className={styles.textBtn}
                                                                onClick={() => setPasswordVisible(!isPasswordVisible)} aria-label={t("auth.togglePassword")}
                                                            >
                                                                <i className={isPasswordVisible ? "bi bi-eye-slash-fill" : "bi bi-eye-fill"}></i>
                                                            </button>
                                                        </span>
                                                    </div>
                                                </div>

                                                <div className={styles.buttonRow}>
                                                    <button
                                                        type="button"
                                                        className={styles.btnSecondary}
                                                        onClick={() => switchMode('forgot')}
                                                    >
                                                        {t("auth.forgotLink")}
                                                    </button>
                                                    <button type="submit" className={styles.btnPrimary} disabled={submitting}>
                                                        {submitting ? t("auth.signingIn") : t("auth.logIn")}
                                                    </button>
                                                </div>
                                            </form>
                                        </>
                                    )}
                                </div>

                                {/* パスワード忘れ画面 */}
                                <div className={`${styles.subView} ${authMode === 'forgot' ? styles.activeSubView : ''}`}>
                                    {authMode === 'forgot' && (
                                        <>
                                            <p className={styles.eyebrow}>{t("auth.recover")}</p>
                                            <h1 className={styles.title}>
                                                {t("auth.forgotHeading")}<span className={styles.dot}>.</span>
                                            </h1>
                                            <p className={styles.subtitle}>
                                                {t("auth.remembered")}{' '}
                                                <button
                                                    type="button"
                                                    className={styles.textBtn}
                                                    onClick={() => switchMode('login')}
                                                >
                                                    {t("auth.logIn")}
                                                </button>
                                            </p>

                                            <form className={styles.form} onSubmit={handleForgot}>
                                                <div className={styles.inputGroup}>
                                                    <label>{t("auth.yourEmail")}</label>
                                                    <input
                                                        type="email"
                                                        required
                                                        value={forgotEmail}
                                                        onChange={(e) => setForgotEmail(e.target.value)}
                                                        placeholder="you@example.com"
                                                    />
                                                </div>

                                                <div className={styles.buttonRow}>
                                                    <button
                                                        type="button"
                                                        className={styles.btnSecondary}
                                                        onClick={() => switchMode('login')}
                                                    >
                                                        {t("common.cancel")}
                                                    </button>
                                                    <button type="submit" className={styles.btnPrimary} disabled={submitting}>
                                                        {t("auth.sendReset")}
                                                    </button>
                                                </div>
                                            </form>
                                        </>
                                    )}
                                </div>

                                {/* Pending画面 */}
                                <div className={`${styles.subView} ${authMode === 'pending' ? styles.activeSubView : ''}`}>
                                    {authMode === 'pending' && (
                                        <div className={styles.pendingContainer}>
                                            <div className={styles.pendingIcon}>
                                                <img
                                                    src={icon}
                                                    alt="icon"
                                                    style={{ width: '100%', height: 'auto' }}
                                                />
                                            </div>
                                            <h1 className={styles.title} style={{ fontSize: '36px' }}>
                                                {t("auth.titles.pending")}
                                                <span className={styles.dot}>.</span>
                                            </h1>
                                            <p className={styles.subtitle}
                                               style={{marginBottom: '24px', lineHeight: '1.6'}}>
                                                {t("auth.pendingCreated")}<br/>
                                                {t("auth.pendingMessage")}
                                            </p>
                                            <button
                                                type="button"
                                                className={styles.btnPrimary}
                                                onClick={() => switchMode('login')}
                                            >
                                                {t("auth.backToLogin")}
                                            </button>
                                        </div>
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    {/* スライド画像オーバーレイ */}
                    <div className={styles.overlayContainer}>
                        <div className={styles.overlay}>
                            {IMAGES.map((src, index) => (
                                <div
                                    key={index}
                                    className={`${styles.slideBg} ${index === currentImgIndex ? styles.activeSlide : ''}`}
                                    style={{ backgroundImage: `url(${src})` }}
                                />
                            ))}
                            <div className={`${styles.overlayPanel} ${styles.overlayLeft}`}>
                                <div className={styles.overlayBrand}>.Mystica</div>
                            </div>
                            <div className={`${styles.overlayPanel} ${styles.overlayRight}`}>
                                <div className={styles.overlayBrand}>.Mystica</div>
                            </div>
                        </div>
                    </div>
                </div>
            </div>
        </>
    );
}
