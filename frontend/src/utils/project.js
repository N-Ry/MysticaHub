// バックエンドの ProjectStatus と揃える
export const STATUS_VARIANT = {
    PLANNING: "neutral",
    ACTIVE: "success",
    ON_HOLD: "warning",
    COMPLETED: "neutral",
    CANCELLED: "danger",
};

export const PROJECT_STATUSES = Object.keys(STATUS_VARIANT);

const FINISHED_STATUSES = ["COMPLETED", "CANCELLED"];

// YYYY-MM-DD だけを Date に渡すと UTC とみなされ、地域によって前日になる
const toLocalDate = (date) => new Date(`${date}T00:00:00`);

/** 期日の当日までは期限内とする */
export function isOverdue({dueDate, status}) {
    if (!dueDate || FINISHED_STATUSES.includes(status)) return false;

    return toLocalDate(dueDate) < new Date().setHours(0, 0, 0, 0);
}

/** YYYY-MM-DD を表示用に変換 */
export function formatProjectDate(date, locale) {
    return toLocalDate(date).toLocaleDateString(locale, {year: "numeric", month: "short", day: "numeric"});
}
