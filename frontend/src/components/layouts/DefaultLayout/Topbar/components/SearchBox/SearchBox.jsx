import styles from "./SearchBox.module.css"

export default function SearchBox() {
    return(
        <div className={styles.searchBox}>
            <i className="bi bi-search"></i>
            <input type="text" placeholder="Search files..."/>
        </div>
    )
}
