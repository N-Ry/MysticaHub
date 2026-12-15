import {useSyncExternalStore} from "react";
import {createPreferenceStore} from "./preferenceStore.js";

export const THEMES = ["system", "light", "dark"];

// キーと適用方法は、描画前に実行する index.html のスクリプトと揃えること
const store = createPreferenceStore("theme", THEMES, () => "system");
const systemDark = window.matchMedia("(prefers-color-scheme: dark)");

/** 実際に表示する配色（light / dark） */
function getResolvedTheme() {
    if (store.get() !== "system") return store.get();

    return systemDark.matches ? "dark" : "light";
}

function applyTheme() {
    // Bootstrap のダークモードと同じ属性を使い、ドロップダウン等もまとめて切り替える
    document.documentElement.dataset.bsTheme = getResolvedTheme();
}

function subscribe(listener) {
    const unsubscribe = store.subscribe(listener);
    systemDark.addEventListener("change", listener);

    return () => {
        unsubscribe();
        systemDark.removeEventListener("change", listener);
    };
}

applyTheme();
subscribe(applyTheme);

export function useTheme() {
    return {
        theme: useSyncExternalStore(subscribe, store.get),
        resolvedTheme: useSyncExternalStore(subscribe, getResolvedTheme),
        setTheme: store.set,
    };
}
