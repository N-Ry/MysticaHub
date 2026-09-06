import {BrowserRouter, Navigate, Route, Routes} from "react-router-dom";

import DefaultLayout from "../components/layouts/DefaultLayout/DefaultLayout.jsx"
import ProtectedRoute from "./ProtectedRoute.jsx";
import AuthRouter from "./AuthRouter.jsx";
import MainRouter from "./MainRouter.jsx";
import AuthLayout from "../components/layouts/AuthLayout/AuthLayout.jsx";

export default function AppRouter() {
    return (
        <BrowserRouter>
            <Routes>
                {/* Authentication */}
                <Route path="/authentication" element={<AuthLayout />}>
                    <Route index element={<AuthRouter />} />
                    <Route path="*" element={<AuthRouter />} />
                </Route>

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
