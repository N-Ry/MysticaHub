import {useSyncExternalStore} from "react";
import {createPreferenceStore} from "../utils/preferenceStore.js";
import ja from "./ja.js";
import en from "./en.js";

const DICTIONARIES = {ja, en};

export const LANGUAGES = [
    {value: "ja", label: "日本語"},
    {value: "en", label: "English"},
];

const store = createPreferenceStore(
    "language",
    LANGUAGES.map(({value}) => value),
    () => navigator.language.toLowerCase().startsWith("ja") ? "ja" : "en",
);

function applyLanguage() {
    document.documentElement.lang = store.get();
}

applyLanguage();
store.subscribe(applyLanguage);

function getMessage(key) {
    const message = key.split(".").reduce((node, part) => node?.[part], DICTIONARIES[store.get()]);

    // 翻訳漏れに気づけるよう、キーをそのまま表示する
    return message ?? key;
}

/** 現在の言語の文言を返す。{name} の形の部分は params の値に置き換える */
export function t(key, params = {}) {
    return getMessage(key).replace(/\{(\w+)}/g, (match, name) => params[name] ?? match);
}

/** t と同じだが、params に React 要素を渡せる（例: ファイル名だけ太字にする） */
export function tRich(key, params) {
    return getMessage(key).split(/\{(\w+)}/).map((part, index) => index % 2 === 1 ? params[part] : part);
}

/** 日時の表示に使うロケール。英語の場合はブラウザの地域設定（en-AU など）を優先する */
export function getLocale() {
    if (store.get() === "ja") return "ja-JP";

    return navigator.language.toLowerCase().startsWith("en") ? navigator.language : "en-US";
}

/** 言語の切り替え時に再描画させるためのフック */
export function useI18n() {
    const language = useSyncExternalStore(store.subscribe, store.get);

    return {language, setLanguage: store.set, locale: getLocale(), t, tRich};
}
