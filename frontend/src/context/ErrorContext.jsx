import { createContext, useContext, useState, useCallback } from 'react';

const ErrorContext = createContext(null);

export function ErrorProvider({ children }) {
    const [error, setError] = useState(null);

    const showError = useCallback((message) => {
        setError(message);
    }, []);

    const hideError = useCallback(() => {
        setError(null);
    }, []);

    return (
        <ErrorContext.Provider value={{ error, showError, hideError }}>
            {children}
        </ErrorContext.Provider>
    );
}

export function useError() {
    return useContext(ErrorContext);
}
