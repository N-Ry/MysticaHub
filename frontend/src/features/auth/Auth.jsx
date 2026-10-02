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

const IMAGES = [bg1, bg2, bg3, bg4, bg5];

export default function Auth() {
    const { login } = useAuth();
    const navigate = useNavigate();
    const [submitting, setSubmitting] = useState(false);

    const [notification, setNotification] = useState({ message: '', type: 'error' });
    const [authMode, setAuthMode] = useState('login'); // 'register' | 'login' | 'forgot' | 'pending'

    const [pageTitle, setPageTitle] = useState("Login");
    const [currentImgIndex, setCurrentImgIndex] = useState(0);

    const [username, setUsername] = useState("");
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const [forgotEmail, setForgotEmail] = useState('');
    const [isPasswordVisible, setPasswordVisible] = useState(false);

    const isRightActive = authMode !== 'register';
    const switchMode = (mode) => {
        setAuthMode(mode);
        if (mode === 'login') setPageTitle("Login");
        else if (mode === 'register') setPageTitle("Register");
        else if (mode === 'forgot') setPageTitle("Forgot Password");
        else if (mode === 'pending') setPageTitle("Approval Pending");

        setPasswordVisible(false);
    };

    async function handleLogin(event) {
        event.preventDefault();
        if (submitting) {
            setNotification({ message: '他に進行している処理があります。時間をおいてもう一度試してください。', type: 'error' });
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
            } else {
                setNotification({ message: 'メールアドレスまたはパスワードが正しくありません', type: 'error' });
            }

        } finally {
            setSubmitting(false);
        }
    }

    async function handleRegister(event) {
        event.preventDefault();

        if (submitting) {
            setNotification({ message: '他に進行している処理があります。時間をおいてもう一度試してください。', type: 'error' });
            return;
        }

        setSubmitting(true);

        try {
            await register(email, password, username);
            setNotification({ message: 'アカウントを作成しました。管理者の承認待ちです。', type: 'success' });
            switchMode('pending');
        } catch (error) {
            setNotification({ message: getFriendlyErrorMessage(error), type: 'error' });
        } finally {
            setSubmitting(false);
        }
    }

    async function handleForgot(event) {
        event.preventDefault();

        if (submitting) {
            setNotification({ message: '他に進行している処理があります。時間をおいてもう一度試してください。', type: 'error' });
            return;
        }

        setSubmitting(true);
        try {
            setNotification({ message: 'パスワード再設定用のメールを送信しました。', type: 'success' });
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
                <title>{pageTitle + " | MysticaHub"}</title>
            </Helmet>

            <AuthNotification
                message={notification.message}
                type={notification.type}
                onClose={() => setNotification({ message: '', type: 'error' })}
            />

            <div className={styles.wrapper}>
                <div className={`${styles.container} ${isRightActive ? styles.rightPanelActive : ''}`}>

                    {/* アカウント登録画面 */}
                    <div className={`${styles.formContainer} ${styles.signUpContainer}`}>
                        <div className={styles.formContent}>
                            <div className={styles.mainForm}>
                                <h1 className={styles.title}>
                                    Create new account
                                    <span className={styles.dot}>.</span>
                                </h1>
                                <p className={styles.subtitle}>
                                    Already A Member?
                                    <button
                                        type="button"
                                        className={styles.textBtn}
                                        onClick={() => switchMode('login')}
                                    >
                                        Log In
                                    </button>
                                </p>

                                <form className={styles.form} onSubmit={handleRegister}>
                                    <div className={styles.row}>
                                        <div className={styles.inputGroup}>
                                            <label>Username</label>
                                            <input
                                                type="text"
                                                value={username}
                                                onChange={(e) => setUsername(e.target.value)}
                                                required
                                            />
                                        </div>
                                    </div>

                                    <div className={styles.inputGroup}>
                                        <label>Email</label>
                                        <input
                                            type="email"
                                            placeholder="example@mystica.jp"
                                            value={email}
                                            onChange={(e) => setEmail(e.target.value)}
                                            required
                                        />
                                    </div>

                                    <div className={`${styles.inputGroup} ${styles.activeInput}`}>
                                        <label>Password</label>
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
                                                    onClick={() => setPasswordVisible(!isPasswordVisible)}
                                                >
                                                    <i className={isPasswordVisible ? "bi bi-eye-slash-fill" : "bi bi-eye-fill"}></i>
                                                </button>
                                            </span>
                                        </div>
                                    </div>

                                    <div className={styles.buttonRow}>
                                        <button type="submit" className={styles.btnPrimary} disabled={submitting}>
                                            {submitting ? 'Processing...' : 'Create account'}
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
                                            <p className={styles.eyebrow}>WELCOME BACK</p>
                                            <h1 className={styles.title}>
                                                Log in to account<span className={styles.dot}>.</span>
                                            </h1>
                                            <p className={styles.subtitle}>
                                                Don't have an account?{' '}
                                                <button
                                                    type="button"
                                                    className={styles.textBtn}
                                                    onClick={() => switchMode('register')}
                                                >
                                                    Sign Up
                                                </button>
                                            </p>

                                            <form className={styles.form} onSubmit={handleLogin}>
                                                <div className={styles.inputGroup}>
                                                    <label>Email</label>
                                                    <input
                                                        type="email"
                                                        required
                                                        value={email}
                                                        onChange={(e) => setEmail(e.target.value)}
                                                        placeholder="example@mystica.jp"
                                                    />
                                                </div>

                                                <div className={styles.inputGroup}>
                                                    <label>Password</label>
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
                                                                onClick={() => setPasswordVisible(!isPasswordVisible)}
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
                                                        Forgot Password?
                                                    </button>
                                                    <button type="submit" className={styles.btnPrimary} disabled={submitting}>
                                                        {submitting ? 'Signing in...' : 'Log In'}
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
                                            <p className={styles.eyebrow}>RECOVER ACCESS</p>
                                            <h1 className={styles.title}>
                                                Forgot password<span className={styles.dot}>.</span>
                                            </h1>
                                            <p className={styles.subtitle}>
                                                Remembered your password?{' '}
                                                <button
                                                    type="button"
                                                    className={styles.textBtn}
                                                    onClick={() => switchMode('login')}
                                                >
                                                    Log In
                                                </button>
                                            </p>

                                            <form className={styles.form} onSubmit={handleForgot}>
                                                <div className={styles.inputGroup}>
                                                    <label>Your Email</label>
                                                    <input
                                                        type="email"
                                                        required
                                                        value={forgotEmail}
                                                        onChange={(e) => setForgotEmail(e.target.value)}
                                                        placeholder="example@mystica.jp"
                                                    />
                                                </div>

                                                <div className={styles.buttonRow}>
                                                    <button
                                                        type="button"
                                                        className={styles.btnSecondary}
                                                        onClick={() => switchMode('login')}
                                                    >
                                                        Cancel
                                                    </button>
                                                    <button type="submit" className={styles.btnPrimary} disabled={submitting}>
                                                        Send Reset Link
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
                                                Approval Pending
                                                <span className={styles.dot}>.</span>
                                            </h1>
                                            <p className={styles.subtitle}
                                               style={{marginBottom: '24px', lineHeight: '1.6'}}>
                                                アカウントの作成が完了しました。<br/>
                                                現在、管理者の承認待ち（Pending）状態です。承認されるとシステムにアクセスできるようになります。
                                            </p>
                                            <button
                                                type="button"
                                                className={styles.btnPrimary}
                                                onClick={() => switchMode('login')}
                                            >
                                                Back to Login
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
