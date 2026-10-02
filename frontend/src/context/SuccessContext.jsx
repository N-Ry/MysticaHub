import { createContext, useContext, useState, useCallback } from 'react';

const SuccessContext = createContext(null);

export function SuccessProvider({ children }) {
    const [successMessage, setSuccessMessage] = useState(null);

    const showSuccess = useCallback((message) => {
        setSuccessMessage(message);
    }, []);

    const hideSuccess = useCallback(() => {
        setSuccessMessage(null);
    }, []);

    return (
        <SuccessContext.Provider value={{ successMessage, showSuccess, hideSuccess }}>
            {children}
        </SuccessContext.Provider>
    );
}

export function useSuccess() {
    return useContext(SuccessContext);
}
