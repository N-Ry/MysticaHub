import {t} from "../i18n/index.js";

export function getFriendlyErrorMessage(error) {
    if (!error) {
        return t("errors.unexpected");
    }

    const status = error.status;
    const code = error.code;
    const message = error.message || '';

    if (status === 400 || code === 'BAD_REQUEST') {
        return t("errors.badRequest");
    }

    if (status === 401 || code === 'UNAUTHORIZED') {
        return t("errors.unauthorized");
    }

    if (status === 403 || code === 'FORBIDDEN') {
        return t("errors.forbidden");
    }

    if (status === 404 || code === 'NOT_FOUND') {
        return t("errors.notFound");
    }

    if (status === 405 || code === 'METHOD_NOT_ALLOWED') {
        return t("errors.methodNotAllowed");
    }

    if (status === 409 || code === 'CONFLICT') {
        return t("errors.conflict");
    }

    if (status === 422 || code === 'VALIDATION_ERROR') {
        return t("errors.validation");
    }

    if (status === 429 || code === 'TOO_MANY_REQUESTS') {
        return t("errors.tooManyRequests");
    }

    if (status >= 500 && status < 600) {
        return t("errors.server");
    }

    if (
        error.name === 'TypeError' &&
        (
            message.includes('Failed to fetch') ||
            message.includes('NetworkError') ||
            message.includes('Load failed')
        )
    ) {
        return t("errors.network");
    }

    if (error.name === 'AbortError') {
        return t("errors.aborted");
    }

    return t("errors.unexpected");
}
