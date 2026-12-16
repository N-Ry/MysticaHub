import {Navigate, Route, Routes} from "react-router-dom";
import AdminRoute from "./AdminRoute.jsx";
import DashboardPage from "../features/dashboard/Dashboard.jsx";
import UserList from "../features/users/pages/UserList/UserList.jsx";
import UserProfile from "../features/users/pages/UserProfile/UserProfile.jsx";
import Files from "../features/files/Files.jsx";
import FileDetail from "../features/files/pages/FileDetail/FileDetail.jsx";
import Projects from "../features/projects/Projects.jsx";
import ProjectDetail from "../features/projects/pages/ProjectDetail/ProjectDetail.jsx";
import Settings from "../features/settings/Settings.jsx";
import Server from "../features/server/Server.jsx";

export default function MainRouter() {
    return (
        <Routes>
            {/* Dashboard */}
            <Route path="/dashboard" element={<DashboardPage />}/>

            {/* Users */}
            <Route path="/users" element={<AdminRoute><UserList /></AdminRoute>}/>
            <Route path="/users/:username" element={<UserProfile />}/>

            {/* Files */}
            <Route path="/files" element={<Files />}/>
            <Route path="/files/:id" element={<FileDetail />}/>

            {/* Projects */}
            <Route path="/projects" element={<Projects />}/>
            <Route path="/projects/:id" element={<ProjectDetail />}/>

            {/* Server */}
            <Route path="/server" element={<Server />}/>

            {/* Settings */}
            <Route path="/settings" element={<Settings />}/>

            {/* Default */}
            <Route path="*" element={<Navigate to="/dashboard" replace/>}/>
        </Routes>
    )
}
