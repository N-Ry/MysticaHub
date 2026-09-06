import styles from "./UserInfo.module.css";
import Avatar from "../Avatar/Avatar.jsx";

export default function UserInfo({user, withAvatar = true}) {
    const info = () => {
        if (user === null) {
            return (
                {
                    icon: "?",
                    name: "Unknown",
                    id: "unknown"
                }
            )
        } else {
            return (
                {
                    icon: user?.username.charAt(0).toUpperCase(),
                    name: user?.username,
                    id: user?.id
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
                    @{info().id}
                </span>
            </div>
        </div>
    )
}
