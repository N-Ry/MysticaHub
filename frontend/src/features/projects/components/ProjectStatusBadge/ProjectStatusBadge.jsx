import Badge from "../../../../components/common/Badge/Badge.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {STATUS_VARIANT} from "../../../../utils/project.js";

export default function ProjectStatusBadge({status}) {
    const {t} = useI18n();

    return <Badge variant={STATUS_VARIANT[status] ?? "neutral"}>{t(`projects.statuses.${status}`)}</Badge>;
}
