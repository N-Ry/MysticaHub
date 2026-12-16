// バックエンドの ProfileService と揃える
export const MAX_LINKS = 5;
export const MAX_LINK_LENGTH = 200;

const ICONS = {
    "github.com": "bi-github",
    "gitlab.com": "bi-gitlab",
    "x.com": "bi-twitter-x",
    "twitter.com": "bi-twitter-x",
    "youtube.com": "bi-youtube",
    "twitch.tv": "bi-twitch",
    "discord.gg": "bi-discord",
    "discord.com": "bi-discord",
    "instagram.com": "bi-instagram",
};

/** 日本語のドメインなどを、サーバーが受け付ける形に直す。URL として読めない場合はそのまま返し、サーバーの検査に任せる */
export function normalizeLink(value) {
    try {
        return new URL(value.trim()).href;
    } catch {
        return value.trim();
    }
}

/** 表示用のアイコンと、https:// などを省いた文字列 */
export function getLinkView(link) {
    const {hostname} = new URL(link);

    return {
        icon: ICONS[hostname.replace(/^www\./, "")] ?? "bi-globe",
        label: link.replace(/^https?:\/\/(www\.)?/i, "").replace(/\/$/, ""),
    };
}
