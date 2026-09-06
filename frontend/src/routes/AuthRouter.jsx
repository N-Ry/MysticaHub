import {Navigate, Route, Routes} from "react-router-dom";
import RegisterForm from "../features/auth/pages/RegisterForm.jsx";
import LoginForm from "../features/auth/pages/LoginForm.jsx";
import PendingPage from "../features/auth/pages/PendingPage.jsx";

export default function AuthRouter() {
    return (
        <Routes>
            {/* Login */}
            <Route path="/login" element={<LoginForm />}/>

            {/* Register Account */}
            <Route path="/register" element={<RegisterForm />}/>

            {/* Pending */}
            <Route path="/register/pending" element={<PendingPage />}/>

            {/* Default */}
            <Route path="*" element={<Navigate to="/login" replace/>}/>
        </Routes>
    );
}
