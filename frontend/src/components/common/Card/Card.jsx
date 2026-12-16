import styles from "./Card.module.css";
import Caption from "../../layouts/Caption/Caption.jsx";

/**
 * 共通カード。title / description / actions を渡すとヘッダーを描画する。
 * - padded=false で body の余白を無くし、中身を角丸でクリップする（テーブル・リスト・コンソール用）
 *   ※ padded=true の場合はクリップしないので、ドロップダウン等がカード外にはみ出せる
 * - fill=true で親の高さいっぱいに広がる
 * - mutedHeader=true でヘッダー背景をグレーにする（ツール系パネル用）
 */
export default function Card({
                                 children,
                                 title,
                                 description,
                                 actions,
                                 padded = true,
                                 fill = false,
                                 mutedHeader = false,
                                 className = "",
                                 bodyClassName = "",
                             }) {
    const hasHeader = title || description || actions;

    const cardClasses = [
        styles.card,
        fill ? styles.fill : "",
        padded ? "" : styles.clip,
        className,
    ].filter(Boolean).join(" ");

    return (
        <section className={cardClasses}>
            {hasHeader && (
                <div className={`${styles.header} ${mutedHeader ? styles.muted : ""}`}>
                    <Caption className={styles.caption} description={description}>
                        {title}
                    </Caption>
                    {actions && (
                        <div className={styles.actions}>
                            {actions}
                        </div>
                    )}
                </div>
            )}
            <div className={`${styles.body} ${padded ? styles.padded : ""} ${bodyClassName}`}>
                {children}
            </div>
        </section>
    );
}
