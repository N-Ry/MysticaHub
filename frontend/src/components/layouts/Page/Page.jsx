import {Helmet} from "react-helmet-async";
import PageHeader from "../PageHeader/PageHeader.jsx";

/**
 * ページ共通の枠。<title> の設定と PageHeader の描画をまとめる。
 * 余白は DefaultLayout の .content に任せ、ここでは追加しない。
 */
export default function Page({title, heading, subtitle, actions, className = "", children}) {
    return (
        <div className={className}>
            <Helmet>
                <title>{`${title} | MysticaHub`}</title>
            </Helmet>

            <PageHeader subtitle={subtitle} actions={actions}>
                {heading ?? title}
            </PageHeader>

            {children}
        </div>
    );
}
