import styles from "./PageHeader.module.css";
import Title from "../Title/Title.jsx";

/**
 * ページ上部の見出し。左にタイトル/サブタイトル、右に actions を配置する。
 */
export default function PageHeader({children, subtitle, actions}) {
    return (
        <div className={styles.header}>
            <Title subtitle={subtitle}>
                {children}
            </Title>
            {actions && (
                <div className={styles.actions}>
                    {actions}
                </div>
            )}
        </div>
    );
}
