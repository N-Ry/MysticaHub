import {Navigate} from "react-router-dom";
import {useAuth} from "../context/AuthContext.jsx";

/** 管理者だけが開ける画面。ProtectedRoute の内側で使う */
export default function AdminRoute({children}) {
    const {user} = useAuth();

    return user?.admin ? children : <Navigate to="/dashboard" replace/>;
}
