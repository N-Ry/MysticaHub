import { Navigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext.jsx";
import UsernameSetup from "../features/auth/pages/UsernameSetup/UsernameSetup.jsx";

export default function ProtectedRoute({children,}) {
    const {user, isAuthenticated, loading} = useAuth();

    if (loading) {
        return (
            <div className="d-flex justify-content-center align-items-center vh-100">
                <div className="spinner-border text-success" role="status"></div>
            </div>
        );
    }

    if (!isAuthenticated) {
        return (
            <Navigate to="/authentication" replace/>
        );
    }

    if (!user.username) return <UsernameSetup/>;

    return children;
}
