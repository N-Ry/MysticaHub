import { Icon } from "./RegisterForm.jsx"

export function Header() {
    return (
        <>
            <h2 className="text-center">Completed!</h2>
            <h5 className="text-center mb-4">
                Your account has been successfully created.
            </h5>
        </>
    )
}

export function Main() {
    return (
        <>
            <div className="mb-4">
                <p>
                    アカウントは正常に作成されました！登録が認証される間でしばらくお待ちください。
                </p>
            </div>
            <div className="form-text d-flex justify-content-center mb-3">
                <a href="#">
                    Back to Sign in
                </a>
            </div>
        </>
    );
};

export default function PendingPage() {
    return (
        <>
            <Icon/>
            <Header/>
            <Main/>
        </>
    )
}
