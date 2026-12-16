import {useState} from "react";
import {Link} from "react-router-dom";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import UserLink from "../../../../components/common/User/UserLink/UserLink.jsx";
import {useI18n} from "../../../../i18n/index.js";
import styles from "./ActivityTimeline.module.css";

const COLLAPSED_COUNT = 3;

const getWorldPage = () => "/server?tab=world";

const TYPE_VIEW = {
    FILE_UPLOADED: {icon: "bi-file-earmark-plus", getLink: (id) => `/files/${id}`},
    CHANGE_SUBMITTED: {icon: "bi-send", getLink: getWorldPage},
    CHANGE_MERGED: {icon: "bi-box-arrow-in-down", getLink: getWorldPage},
    WORLD_OVERRIDDEN: {icon: "bi-globe-asia-australia", getLink: getWorldPage},
};

/** 多いときは先頭だけを表示し、残りはボタンで開く */
export default function ActivityTimeline({items}) {
    const {t, tRich, locale} = useI18n();
    const [isExpanded, setIsExpanded] = useState(false);

    const hiddenCount = items.length - COLLAPSED_COUNT;
    const visibleItems = isExpanded ? items : items.slice(0, COLLAPSED_COUNT);

    return (
        <>
            <ul className={styles.list}>
                {visibleItems.map(({type, id, title, actor, actorUsername, at}) => (
                    <li key={`${type}-${id}`} className={styles.row}>
                        <i className={`bi ${TYPE_VIEW[type].icon} ${styles.icon}`}></i>
                        <span className={styles.text}>
                            {tRich(`dashboard.activityTypes.${type}`, {
                                name: <UserLink key="name" name={actor ?? t("common.unknown")} username={actorUsername}/>,
                                title: <Link key="title" to={TYPE_VIEW[type].getLink(id)} className={styles.title}>{title}</Link>,
                            })}
                        </span>
                        <time className={styles.date} dateTime={at}>
                            {new Date(at).toLocaleString(locale, {
                                month: "numeric", day: "numeric", hour: "2-digit", minute: "2-digit",
                            })}
                        </time>
                    </li>
                ))}
            </ul>
            {hiddenCount > 0 && (
                <div className={styles.more}>
                    <Button
                        variant="ghost"
                        size="sm"
                        aria-expanded={isExpanded}
                        onClick={() => setIsExpanded(!isExpanded)}
                    >
                        {isExpanded ? t("dashboard.showLess") : t("dashboard.showMore", {count: hiddenCount})}
                        <i className={`bi ${isExpanded ? "bi-chevron-up" : "bi-chevron-down"}`}></i>
                    </Button>
                </div>
            )}
        </>
    );
}
