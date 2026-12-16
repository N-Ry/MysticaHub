import {Link} from "react-router-dom";
import styles from "./UserInfo.module.css";
import Avatar from "../Avatar/Avatar.jsx";
import {useI18n} from "../../../../i18n/index.js";

/** アバターと名前。押すとプロフィールを開く（ユーザーネームが未作成の場合は表示だけ） */
export default function UserInfo({user, withAvatar = true}) {
    const {t} = useI18n();
    const info = () => {
        if (user === null) {
            return (
                {
                    icon: "?",
                    name: t("common.unknown"),
                    address: "-"
                }
            )
        } else {
            return (
                {
                    icon: user?.displayName.charAt(0).toUpperCase(),
                    name: user?.displayName,
                    address: user?.address ?? t("username.notCreated")
                }
            )
        }
    }


    const content = (
        <>
            {withAvatar && <Avatar url={user?.avatarUrl}>{info().icon}</Avatar>}
            <div className={styles.info}>
                <span className={styles.displayName}>
                    {info().name}
                </span>
                <span className={styles.username} title={info().address}>
                    {info().address}
                </span>
            </div>
        </>
    );

    if (!user?.username) return <div className={styles.cell}>{content}</div>;

    // 行のクリックで別の画面を開く一覧でも使うため、親には伝えない
    return (
        <Link
            to={`/users/${user.username}`}
            className={`${styles.cell} ${styles.link}`}
            onClick={(event) => event.stopPropagation()}
        >
            {content}
        </Link>
    );
}
