import { AuthProvider } from "./context/AuthContext.jsx";

import AppRouter from "./routes/AppRouter.jsx";
import {ErrorProvider} from "./context/ErrorContext.jsx";
import {SuccessProvider} from "./context/SuccessContext.jsx";
import {HelmetProvider} from "react-helmet-async";

export default function App() {
    return (
        <AuthProvider>
            <HelmetProvider>
                <ErrorProvider>
                    <SuccessProvider>
                        <AppRouter />
                    </SuccessProvider>
                </ErrorProvider>
            </HelmetProvider>
        </AuthProvider>
    );
}
