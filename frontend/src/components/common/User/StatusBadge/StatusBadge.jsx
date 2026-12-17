import Badge from "../../Badge/Badge.jsx";
import {useI18n} from "../../../../i18n/index.js";

const STATUS = {
    enabled: {labelKey: "users.active", variant: "success"},
    locked: {labelKey: "users.locked", variant: "danger"},
    pending: {labelKey: "users.pending", variant: "warning"},
    rejected: {labelKey: "users.rejected", variant: "neutral"},
};

export default function StatusBadge({status}) {
    const {t} = useI18n();
    const view = STATUS[status];
    if (!view) return null;

    return (
        <Badge variant={view.variant}>
            {t(view.labelKey)}
        </Badge>
    );
}
