import { useState } from 'react';
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../../context/AuthContext.jsx";
import Alert from "../components/Alert/Alert.jsx"
import icon from "../../../assets/images/icon_login.gif"

export function Icon() {
    return (
        <div style={{ display: 'flex', justifyContent: 'center' }}>
            <img
                src={icon}
                style={{ width: '50%', height: 'auto' }}
                alt="icon"
            />
        </div>
    )
}

export function Header() {
    return (
        <>
            <h2 className="text-center">Sign in</h2>
            <h5 className="text-center mb-5">MysticaHub</h5>
        </>
    )
}

export function Form({setError}){
    const navigate = useNavigate();
    const { login } = useAuth();
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const [submitting, setSubmitting] = useState(false);

    async function handleSubmit(event) {
        event.preventDefault();

        setError("");
        setSubmitting(true);

        try {
            await login(email, password);
            navigate("/dashboard");
        } catch {
            setError(
                "メールアドレスまたはパスワードが正しくありません。"
            );
        } finally {
            setSubmitting(false);
        }
    }

    return (
        <form onSubmit={handleSubmit}>
            <div className="mb-3">
                <label htmlFor="email" className="form-label">
                    Email address
                </label>
                <input
                    type="email"
                    className="form-control"
                    required
                    placeholder="name@example.com"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                />
            </div>
            <div className="mb-5">
                <label htmlFor="password" className="form-label">
                    Password
                </label>
                <input
                    type="password"
                    className="form-control"
                    required
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                />
                <div id="passwordHelpBlock" className="form-text d-flex justify-content-end">
                    <a href="#">Forgot password?</a>
                </div>
            </div>
            <button
                type="submit"
                className="btn btn-primary w-100 mb-4"
                disabled={submitting}>
                {submitting ? "Signing in..." : "Sign in"}
            </button>
        </form>
    );
};

export default function LoginForm() {
    const [error, setError] = useState("");

    return (
        <>
            <Icon />
            <Header />
            <Alert
                message={error}
                type={"danger"}
                setter={setError}
            />
            <Form
                setError={setError}
            />
        </>
    )
}
