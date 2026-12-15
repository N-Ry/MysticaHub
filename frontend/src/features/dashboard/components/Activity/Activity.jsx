import {useEffect, useMemo, useRef} from "react";
import Card from "../../../../components/common/Card/Card.jsx";
import styles from "./Activity.module.css";
import {useI18n} from "../../../../i18n/index.js";

const LEVELS = [0, 1, 2, 3, 4];

const DAYS = 7;
// セル幅(18px) + gap(4px)。Activity.module.css と合わせること
const WEEK_WIDTH = 22;

// 日曜始まりの曜日名（2023-01-01 は日曜日）
function getDayLabels(locale) {
    return Array.from({length: DAYS}, (_, day) =>
        new Date(2023, 0, 1 + day).toLocaleDateString(locale, {weekday: "short"}));
}

function cellClass(level) {
    return `${styles.cell} ${styles[`level${level}`]}`;
}

// Activity level
function getActivityLevel(count) {
    if (count === 0) {
        return 0;
    }
    if (count <= 2) {
        return 1;
    }
    if (count <= 5) {
        return 2;
    }
    if (count <= 8) {
        return 3;
    }
    return 4;
}

// Date formatter
function formatDate(date, locale) {
    return date.toLocaleDateString(
        locale,
        {
            month: "short",
            day: "numeric",
            year: "numeric"
        }
    );
}

// Dummy data
function generateActivityData() {
    const today = new Date();
    const year = today.getFullYear();
    const startDate = new Date(year, 0, 1);

    const diffTime = today.getTime() - startDate.getTime();

    const diffDays = Math.floor(diffTime / (1000 * 60 * 60 * 24));

    const data = [];

    for (let i = 0; i <= diffDays; i++) {
        const date = new Date(year, 0, 1 + i);

        const count = Math.floor(Math.random() * 12);

        data.push({date, count});
    }

    return data;
}


// Convert daily data into weeks. (Sunday -> Saturday)
function createWeeks(activityData) {
    if (activityData.length === 0) {
        return [];
    }

    const weeks = [];
    let currentWeek = [];

    const firstDay = activityData[0].date.getDay();

    for (let i = 0; i < firstDay; i++) {
        currentWeek.push(null);
    }

    activityData.forEach((item) => {
            currentWeek.push(item);

            if (item.date.getDay() === 6) {
                weeks.push(currentWeek);

                currentWeek = [];
            }
        }
    );

    if (currentWeek.length > 0) {
        while (currentWeek.length < DAYS) {
            currentWeek.push(null);
        }

        weeks.push(currentWeek);
    }

    return weeks;
}

// Create month labels.
function createMonthLabels(weeks, locale) {
    const labels = [];
    let previousMonth = null;

    weeks.forEach((week, weekIndex) => {
            const firstValidItem = week.find(item => item !== null);

            if (!firstValidItem) {
                return;
            }

            const month = firstValidItem.date.getMonth();

            if (month !== previousMonth) {
                labels.push({weekIndex, label: firstValidItem.date.toLocaleDateString(locale, {month: "short"})});
                previousMonth = month;
            }
        }
    );

    return labels;
}


export default function Activity() {
    const {t, locale} = useI18n();
    // Scroll container
    const activityScrollRef = useRef(null);

    // Activity data
    const activityData = useMemo(() => generateActivityData(), []);

    // Weeks
    const weeks = useMemo(() => createWeeks(activityData), [activityData]);

    // Month labels
    const monthLabels = useMemo(() => createMonthLabels(weeks, locale), [weeks, locale]);

    // Total activities
    const totalActivities = activityData.reduce((total, item) => total + item.count, 0);

    // Current year
    const currentYear = new Date().getFullYear();

    // 初期表示時に右端へ移動
    useEffect(() => {
        const element = activityScrollRef.current;

        if (!element) {
            return;
        }

        const offset = element.clientWidth * 0.6;

        element.scrollLeft = Math.max(0, element.scrollWidth - element.clientWidth - offset);

    }, []);

    return (
        <Card
            title={t("dashboard.activity")}
            description={t("dashboard.activityDescription")}
            padded={false}
            actions={
                <div className={styles.summary}>
                    <strong>{totalActivities}</strong>
                    <span>{t("dashboard.activityYear", {year: currentYear})}</span>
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

                <div className={styles.scroll} ref={activityScrollRef}>
                    <div className={styles.months}>
                        {monthLabels.map(({weekIndex, label}) => (
                            <span key={`${label}-${weekIndex}`} style={{left: weekIndex * WEEK_WIDTH}}>
                                {label}
                            </span>
                        ))}
                    </div>

                    <div className={styles.grid}>
                        {weeks.map((week, weekIndex) => (
                            <div key={weekIndex} className={styles.week}>
                                {week.map((item, dayIndex) => {
                                    if (!item) {
                                        return <div key={dayIndex} className={`${styles.cell} ${styles.empty}`}/>;
                                    }

                                    const {date, count} = item;

                                    return (
                                        <div
                                            key={date.toISOString()}
                                            className={cellClass(getActivityLevel(count))}
                                            title={t("dashboard.activityDay", {date: formatDate(date, locale), count})}
                                        />
                                    );
                                })}
                            </div>
                        ))}
                    </div>
                </div>
            </div>

            <div className={styles.legend}>
                <span>{t("dashboard.less")}</span>
                {LEVELS.map((level) => (
                    <div key={level} className={cellClass(level)}/>
                ))}
                <span>{t("dashboard.more")}</span>
            </div>
        </Card>
    );
}
