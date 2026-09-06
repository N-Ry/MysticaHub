import { useEffect, useMemo, useRef } from "react";

const DAY_LABELS = [
    "Sun",
    "Mon",
    "Tue",
    "Wed",
    "Thu",
    "Fri",
    "Sat"
];

const MONTH_LABELS = [
    "Jan",
    "Feb",
    "Mar",
    "Apr",
    "May",
    "Jun",
    "Jul",
    "Aug",
    "Sep",
    "Oct",
    "Nov",
    "Dec"
];

const DAYS = 7;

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
function formatDate(date) {
    return date.toLocaleDateString(
        "en-US",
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
function createMonthLabels(weeks) {
    const labels = [];
    let previousMonth = null;

    weeks.forEach((week, weekIndex) => {
            const firstValidItem = week.find(item => item !== null);

            if (!firstValidItem) {
                return;
            }

            const month = firstValidItem.date.getMonth();

            if (month !== previousMonth) {
                labels.push({weekIndex, label: MONTH_LABELS[month]});
                previousMonth = month;
            }
        }
    );

    return labels;
}


function Activity() {
     // Scroll container
    const activityScrollRef = useRef(null);

    // Activity data
    const activityData = useMemo(() => generateActivityData(), []);

    // Weeks
    const weeks = useMemo(() => createWeeks(activityData), [activityData]);

    // Month labels
    const monthLabels = useMemo(() => createMonthLabels(weeks), [weeks]);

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
        <section className="dashboard-card activity-card">
            <div className="card-header">
                <div>
                    <h2 className="card-title">
                        Activity
                    </h2>
                    <p className="card-description">
                        Your file activity
                    </p>
                </div>

                <div className="activity-summary">
                    <strong>
                        {totalActivities}
                    </strong>
                    <span>
                    file activities in {currentYear}
                </span>
                </div>
            </div>

            <div className="activity-container">
                <div className="activity-chart">
                    <div className="activity-body">

                        <div className="activity-days">
                            {DAY_LABELS.map((day, index) => (
                                    <span key={day} className={index % 2 === 0 ? "empty-label" : ""}>
                                        {day}
                                    </span>
                                )
                            )}
                        </div>

                        <div className="activity-scroll" ref={activityScrollRef}>
                            <div className="activity-months">
                                {monthLabels.map(({weekIndex, label}) => (
                                        <span key={`${label}-${weekIndex}`} style={{left: weekIndex * 22}}>
                                            {label}
                                        </span>
                                    )
                                )}
                            </div>

                            <div className="activity-grid">
                                {weeks.map((week, weekIndex) => (
                                        <div key={weekIndex} className="activity-week">
                                            {week.map((item, dayIndex) => {
                                                    if (!item) {
                                                        return (
                                                            <div key={dayIndex} className="activity-cell empty"/>
                                                        );
                                                    }

                                                    const {date, count} = item;

                                                    return (
                                                        <div key={date.toISOString()}
                                                             className={`activity-cell level-${getActivityLevel(count)}`}
                                                             title={`${formatDate(date)}: ${count} activities`}
                                                        />
                                                    );
                                                }
                                            )}
                                        </div>
                                    )
                                )}
                            </div>
                        </div>
                    </div>
                </div>
            </div>

            <div className="activity-legend">
                <span>
                    Less
                </span>
                <div className="activity-cell level-0" />
                <div className="activity-cell level-1" />
                <div className="activity-cell level-2" />
                <div className="activity-cell level-3" />
                <div className="activity-cell level-4" />
                <span>
                    More
                </span>
            </div>
        </section>
    );
}

export default Activity;
