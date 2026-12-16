import {Link} from "react-router-dom";
import styles from "./UserLink.module.css";

/** プロフィールへのリンク。ユーザーネームが未作成の場合は、名前だけを表示する */
export default function UserLink({name, username}) {
    if (!username) return name;

    // 行のクリックで別の画面を開く一覧でも使うため、親には伝えない
    return (
        <Link to={`/users/${username}`} className={styles.link} onClick={(event) => event.stopPropagation()}>
            {name}
        </Link>
    );
}
