import Caption from "../../../../components/layouts/Caption/Caption.jsx";
import {Button} from "../../../../components/common/Buttons/Buttons.jsx";
import styles from "./QuickAccess.module.css";
import {useI18n} from "../../../../i18n/index.js";

// TODO: API から取得する（現在はダミーデータ）
const QUICK_ACCESS_ITEMS = [
    {id: 1, name: "Documents", icon: "bi-folder", count: 24},
    {id: 2, name: "Projects", icon: "bi-folder", count: 12},
    {id: 3, name: "Images", icon: "bi-image", count: 38},
    {id: 4, name: "Downloads", icon: "bi-download", count: 16},
];

export default function QuickAccess() {
    const {t} = useI18n();
    return (
        <section>
            <div className={styles.header}>
                <Caption description={t("dashboard.quickAccessDescription")}>
                    {t("dashboard.quickAccess")}
                </Caption>
                <Button variant="ghost" size="sm">
                    {t("common.viewAll")}
                    <i className="bi bi-arrow-right"></i>
                </Button>
            </div>

            <div className={styles.grid}>
                {QUICK_ACCESS_ITEMS.map((item) => (
                    <div key={item.id} className={styles.item}>
                        <div className={styles.icon}>
                            <i className={`bi ${item.icon}`}></i>
                        </div>

                        <div className={styles.info}>
                            <h3 className={styles.name}>
                                {item.name}
                            </h3>
                            <span className={styles.meta}>
                                {t("common.fileCount", {count: item.count})}
                            </span>
                        </div>

                        <button type="button" className={styles.menu} aria-label={t("common.moreActions")}>
                            <i className="bi bi-three-dots-vertical"></i>
                        </button>
                    </div>
                ))}
            </div>
        </section>
    );
}
