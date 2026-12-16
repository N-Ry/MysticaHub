import {useEffect, useMemo, useRef, useState} from "react";
import {getActivity, getActivityOfDay} from "../../../../api/dashboardApi.js";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import Card from "../../../../components/common/Card/Card.jsx";
import {useError} from "../../../../context/ErrorContext.jsx";
import {useI18n} from "../../../../i18n/index.js";
import {getFriendlyErrorMessage} from "../../../../utils/errorHandler.js";
import ActivityTimeline from "../ActivityTimeline/ActivityTimeline.jsx";
import styles from "./Activity.module.css";

const LEVELS = [0, 1, 2, 3, 4];
const DAYS = 7;
const DAY_MS = 24 * 60 * 60 * 1000;
// セル幅(18px) + gap(4px)。Activity.module.css と合わせること
const WEEK_WIDTH = 22;

// 少人数で使うため、数件でも濃淡が付くようにする
function getLevel(count) {
    if (count >= 5) return 4;
    if (count >= 3) return 3;
    return count;
}

// API の日付は日本時間の日。閲覧する地域で前後にずれないよう、UTC の日付として扱う
const parseDate = (value) => new Date(`${value}T00:00:00Z`);
const formatDate = (date, locale, options) => date.toLocaleDateString(locale, {...options, timeZone: "UTC"});

// 日曜始まりの曜日名（2023-01-01 は日曜日）
function getDayLabels(locale) {
    return Array.from({length: DAYS}, (_, day) =>
        formatDate(new Date(Date.UTC(2023, 0, 1 + day)), locale, {weekday: "short"}));
}

/** 日曜から土曜までの週ごとに分ける。期間の外は null */
function createWeeks({from, to, days}) {
    const start = parseDate(from);
    const end = parseDate(to);
    const cells = Array(start.getUTCDay()).fill(null);

    for (let time = start.getTime(); time <= end.getTime(); time += DAY_MS) {
        const date = new Date(time);
        const key = date.toISOString().slice(0, 10);
        cells.push({key, date, count: days[key] ?? 0});
    }
    while (cells.length % DAYS !== 0) cells.push(null);

    return Array.from({length: cells.length / DAYS}, (_, week) => cells.slice(week * DAYS, (week + 1) * DAYS));
}

/** 月の変わる週に付ける見出し */
function createMonthLabels(weeks, locale) {
    const labels = [];
    let previousMonth = null;

    weeks.forEach((week, weekIndex) => {
        const {date} = week.find((cell) => cell !== null);
        if (date.getUTCMonth() === previousMonth) return;

        previousMonth = date.getUTCMonth();
        labels.push({weekIndex, label: formatDate(date, locale, {month: "short"})});
    });

    return labels;
}

/** 全員分の制作の記録。日を選ぶと、下の一覧がその日の分に替わる */
export default function Activity() {
    const {t, locale} = useI18n();
    const {showError} = useError();
    const scrollRef = useRef(null);
    const [overview, setOverview] = useState(null);
    const [failed, setFailed] = useState(false);
    const [selectedDay, setSelectedDay] = useState(null);
    const [dayItems, setDayItems] = useState(null); // {day, items}

    const weeks = useMemo(() => overview ? createWeeks(overview) : [], [overview]);
    const monthLabels = useMemo(() => createMonthLabels(weeks, locale), [weeks, locale]);

    useEffect(() => {
        let ignore = false;

        getActivity()
            .then((data) => {
                if (!ignore) setOverview(data);
            })
            .catch(() => {
                if (!ignore) setFailed(true);
            });

        return () => {
            ignore = true;
        };
    }, []);

    // 狭い画面でも、最新の週から見えるようにする
    useEffect(() => {
        if (scrollRef.current) scrollRef.current.scrollLeft = scrollRef.current.scrollWidth;
    }, [overview]);

    useEffect(() => {
        if (!selectedDay) return;
        let ignore = false;

        getActivityOfDay(selectedDay)
            .then((items) => {
                if (!ignore) setDayItems({day: selectedDay, items});
            })
            .catch((error) => {
                if (ignore) return;
                setSelectedDay(null);
                showError(getFriendlyErrorMessage(error));
            });

        return () => {
            ignore = true;
        };
    }, [selectedDay, showError]);

    const formatLongDate = (date) => formatDate(date, locale, {year: "numeric", month: "short", day: "numeric"});

    const renderCell = (cell, index) => {
        if (!cell) return <div key={index} className={styles.cell}/>;

        const {key, date, count} = cell;
        const className = `${styles.cell} ${styles[`level${getLevel(count)}`]}`;
        const label = t("dashboard.activityDay", {date: formatLongDate(date), count});

        // 何も無い日は選べない。キーボードで移動する数も減らせる
        if (count === 0) return <div key={key} className={className} title={label}/>;

        return (
            <button
                key={key}
                type="button"
                className={className}
                title={label}
                aria-label={label}
                aria-pressed={key === selectedDay}
                onClick={() => setSelectedDay(key === selectedDay ? null : key)}
            />
        );
    };

    const renderTimeline = () => {
        const items = selectedDay ? (dayItems?.day === selectedDay ? dayItems.items : null) : overview.recent;

        if (!items) return <p className={styles.note}>{t("common.loading")}</p>;
        if (items.length === 0) return <p className={styles.note}>{t("dashboard.activityEmpty")}</p>;
        // 日を切り替えたら、開いた一覧は閉じた状態に戻す
        return <ActivityTimeline key={selectedDay ?? "recent"} items={items}/>;
    };

    if (!overview) {
        return (
            <Card title={t("dashboard.activity")} description={t("dashboard.activityDescription")} padded={false}>
                <p className={styles.note}>{t(failed ? "dashboard.activityUnavailable" : "common.loading")}</p>
            </Card>
        );
    }

    const total = Object.values(overview.days).reduce((sum, count) => sum + count, 0);

    return (
        <Card
            title={t("dashboard.activity")}
            description={t("dashboard.activityDescription")}
            padded={false}
            actions={
                <div className={styles.summary}>
                    <strong>{total}</strong>
                    <span>{t("dashboard.activityTotal")}</span>
                </div>
            }
        >
            <div className={styles.chart}>
                <div className={styles.days}>
                    {getDayLabels(locale).map((day, index) => (
                        <span key={day} className={index % 2 === 0 ? styles.hiddenLabel : ""}>
                            {day}
                        </span>
                    ))}
                </div>

                <div className={styles.scroll} ref={scrollRef}>
                    <div className={styles.months}>
                        {monthLabels.map(({weekIndex, label}) => (
                            <span key={weekIndex} style={{left: weekIndex * WEEK_WIDTH}}>
                                {label}
                            </span>
                        ))}
                    </div>

                    <div className={styles.grid}>
                        {weeks.map((week, weekIndex) => (
                            <div key={weekIndex} className={styles.week}>
                                {week.map(renderCell)}
                            </div>
                        ))}
                    </div>
                </div>
            </div>

            <div className={styles.footer}>
                <span className={styles.hint}>{total > 0 && t("dashboard.activityHint")}</span>
                <div className={styles.legend}>
                    <span>{t("dashboard.less")}</span>
                    {LEVELS.map((level) => (
                        <div key={level} className={`${styles.cell} ${styles[`level${level}`]}`}/>
                    ))}
                    <span>{t("dashboard.more")}</span>
                </div>
            </div>

            <div className={styles.timeline} aria-live="polite">
                <div className={styles.timelineHeader}>
                    <h3>
                        {selectedDay
                            ? t("dashboard.dayActivity", {date: formatLongDate(parseDate(selectedDay))})
                            : t("dashboard.recentActivity")}
                    </h3>
                    {selectedDay && (
                        <Button variant="ghost" size="sm" onClick={() => setSelectedDay(null)}>
                            {t("dashboard.showRecent")}
                        </Button>
                    )}
                </div>
                {renderTimeline()}
            </div>
        </Card>
    );
}
