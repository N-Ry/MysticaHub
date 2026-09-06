import { useState } from 'react';
import { useNavigate } from "react-router-dom";
import { register } from "../../../api/authApi.js";
import Alert from "../components/Alert/Alert.jsx";
import icon from "../../../assets/images/icon_register.gif"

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
        <h2 className="text-center mb-4">Register Your Account</h2>
    )
}

export function Form({setError}) {
    const navigate = useNavigate();
    const [username, setUsername] = useState("");
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [passwordConfirm, setPasswordConfirm] = useState("");
    const [submitting, setSubmitting] = useState(false);


    async function handleSubmit(event) {
        event.preventDefault();

        setError("");

        if (password !== passwordConfirm) {
            setError("パスワードが一致しません。");
            return;
        }

        setSubmitting(true);

        try {
            await register(
                email,
                password,
                username
            );

            navigate(
                "/login",
                {state: {message: "アカウントを作成しました。ログインしてください。"}}
            );

        } catch (error) {
            setError(error.message);
        } finally {
            setSubmitting(false);
        }
    }

    return (
        <form onSubmit={handleSubmit}>
            <label htmlFor="username" className="form-label">
                Username
            </label>
            <div className="input-group mb-3">
                <span className="input-group-text" id="basic-addon1">
                    @
                </span>
                <input
                    type="text"
                    className="form-control"
                    value={username}
                    onChange={(event) =>
                        setUsername(
                            event.target.value
                        )
                    }
                    required
                />
            </div>

            <div className="mb-3">
                <label htmlFor="email" className="form-label">
                    Email address
                </label>
                <input
                    className="form-control"
                    placeholder="name@example.com"
                    value={email}
                    onChange={(event) =>
                        setEmail(
                            event.target.value
                        )
                    }
                    required
                />
            </div>

            <hr className="my-4 border-primary" />

            <div className="mb-4">
                <label htmlFor="password" className="form-label">
                    Password
                </label>
                <input
                    className="form-control"
                    type="password"
                    value={password}
                    onChange={(event) =>
                        setPassword(
                            event.target.value
                        )
                    }
                    minLength={8}
                    required
                />
            </div>

            <div className="mb-4">
                <label htmlFor="password" className="form-label">
                    Confirm Password
                </label>
                <input
                    className="form-control"
                    type="password"
                    value={passwordConfirm}
                    onChange={(event) =>
                        setPasswordConfirm(
                            event.target.value
                        )
                    }
                    minLength={8}
                    required
                />
                <span id="passwordHelpInline" className="form-text">
                Password must be 8-20 characters long and contain at least one letter,
                one number, and one special character.
              </span>
            </div>

            <button
                type="submit"
                className="btn btn-success w-100 mb-3"
                disabled={submitting}
            >
                {submitting ? "Registering..." : "Register"}
            </button>

            <div className="text-center">
                <a href="/src/features/auth/pages/LoginForm">Already have an account?</a>
            </div>
        </form>
    );
};

export default function RegisterForm() {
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
