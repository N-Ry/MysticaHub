import {BrowserRouter, Navigate, Route, Routes} from "react-router-dom";

import DefaultLayout from "../components/layouts/DefaultLayout/DefaultLayout.jsx"
import ProtectedRoute from "./ProtectedRoute.jsx";
import MainRouter from "./MainRouter.jsx";
import Auth from "../features/auth/Auth.jsx";

export default function AppRouter() {
    return (
        <BrowserRouter>
            <Routes>
                {/* Authentication */}
                <Route path="/authentication" element={<Auth/>} />

                {/* Main */}
                <Route path="/" element={
                    <ProtectedRoute>
                        <DefaultLayout />
                    </ProtectedRoute>
                }>
                    <Route index element={<MainRouter />} />
                    <Route path="*" element={<MainRouter />} />
                </Route>

                {/* Default */}
                <Route path="*" element={
                    <Navigate to="/dashboard" replace/>
                }/>
            </Routes>
        </BrowserRouter>
    );
}
