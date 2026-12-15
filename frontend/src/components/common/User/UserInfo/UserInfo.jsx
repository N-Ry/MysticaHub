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


    return (
        <div className={styles.cell}>
            {withAvatar && <Avatar>{info().icon}</Avatar>}
            <div className={styles.info}>
                <span className={styles.displayName}>
                    {info().name}
                </span>
                <span className={styles.username} title={info().address}>
                    {info().address}
                </span>
            </div>
        </div>
    )
}
