import {createContext, useContext, useEffect, useState,} from "react";

import {getCurrentUser, login as loginApi, logout as logoutApi,} from "../api/authApi.js";


const AuthContext = createContext(null);


export function AuthProvider({ children }) {
    const [user, setUser] = useState(null);
    const [loading, setLoading] = useState(true);

    useEffect(() => {
        async function checkAuth() {
            try {
                const currentUser = await getCurrentUser();
                setUser(currentUser);
            } catch {
                setUser(null);
            } finally {
                setLoading(false);
            }
        }

        checkAuth();
    }, []);

    async function login(email, password) {
        const user = await loginApi(email, password);
        setUser(user);
        return user;
    }

    async function logout() {
        try {
            await logoutApi();
        } finally {
            setUser(null);
        }
    }

    const value = {
        user,
        loading,
        isAuthenticated: user !== null,
        login,
        logout,
        updateUser: setUser,
    };

    return (
        <AuthContext.Provider value={value}>
            {children}
        </AuthContext.Provider>
    );
}

export function useAuth() {
    return useContext(AuthContext);
}
