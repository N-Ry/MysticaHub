import {t} from "../i18n/index.js";
import {getFriendlyErrorMessage} from "./errorHandler.js";

export const ADDRESS_DOMAIN = "@mystica.jp";

// input の pattern 用。形式はバックエンドの Username.java と揃える
export const USERNAME_PATTERN = "[a-z0-9](?:[a-z0-9]|[._\\-](?=[a-z0-9])){2,29}";

// バックエンドの AuthService と揃える
export const MAX_DISPLAY_NAME_LENGTH = 30;

// 以下はバックエンドの ProfileService と揃える
export const MAX_BIO_LENGTH = 200;
export const MINECRAFT_NAME_PATTERN = "[A-Za-z0-9_]{3,16}";

const ERROR_KEYS = {
    EMAIL_ALREADY_REGISTERED: "auth.emailTaken",
    USERNAME_UNAVAILABLE: "username.unavailable",
    USERNAME_ALREADY_SET: "username.alreadySet",
    INVALID_USERNAME: "username.hint",
    INVALID_DISPLAY_NAME: "settings.displayNameHint",
    INVALID_BIO: "settings.bioHint",
    INVALID_MINECRAFT_NAME: "settings.minecraftNameHint",
    INVALID_LINK: "settings.linksHint",
    INVALID_AVATAR: "settings.avatarInvalid",
};

/** 登録や、名前の作成・変更で起きたエラーの文言 */
export function getAccountErrorMessage(error) {
    const key = ERROR_KEYS[error.code];
    return key ? t(key) : getFriendlyErrorMessage(error);
}
