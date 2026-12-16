import {useState} from "react";
import styles from "./Avatar.module.css"

/** 丸いアイコン。url の画像が無いか読み込めないときは、children（名前の頭文字）を表示する */
export default function Avatar({children, url, className = styles.avatar}) {
    const [failedUrl, setFailedUrl] = useState(null);

    return(
        <div className={className}>
            {url && url !== failedUrl
                ? <img className={styles.image} src={url} alt="" onError={() => setFailedUrl(url)}/>
                : children}
        </div>
    )
}
