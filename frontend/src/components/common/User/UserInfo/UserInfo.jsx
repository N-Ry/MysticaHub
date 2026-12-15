import styles from "./UserInfo.module.css";
import Avatar from "../Avatar/Avatar.jsx";
import {useI18n} from "../../../../i18n/index.js";

export default function UserInfo({user, withAvatar = true}) {
    const {t} = useI18n();
    const info = () => {
        if (user === null) {
            return (
                {
                    icon: "?",
                    name: t("common.unknown"),
                    email: "-"
                }
            )
        } else {
            return (
                {
                    icon: user?.username.charAt(0).toUpperCase(),
                    name: user?.username,
                    email: user?.email
                }
            )
        }
    }


    return (
        <div className={styles.cell}>
            {withAvatar && <Avatar>{info().icon}</Avatar>}
            <div className={styles.info}>
                <span className={styles.displayName}>
                    {info().name}
                </span>
                <span className={styles.username}>
                    {info().email}
                </span>
            </div>
        </div>
    )
}
