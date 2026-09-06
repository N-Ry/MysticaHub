import {Navigate, Route, Routes} from "react-router-dom";
import DashboardPage from "../features/dashboard/Dashboard.jsx";
import UserList from "../features/users/pages/UserList/UserList.jsx";
import Files from "../features/files/Files.jsx";
import Server from "../features/server/Server.jsx";

export default function MainRouter() {
    return (
        <Routes>
            {/* Dashboard */}
            <Route path="/dashboard" element={<DashboardPage />}/>

            {/* Users */}
            <Route path="/users" element={<UserList />}/>

            {/* Users */}
            <Route path="/files" element={<Files />}/>

            {/* Users */}
            <Route path="/server" element={<Server />}/>

            {/* Default */}
            <Route path="*" element={<Navigate to="/dashboard" replace/>}/>
        </Routes>
    )
}
