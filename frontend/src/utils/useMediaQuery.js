import {useCallback, useSyncExternalStore} from "react";

/** query（例: "(max-width: 768px)"）に当てはまるか。CSS だけでは切り替えられない、部品ごとの出し分けに使う */
export function useMediaQuery(query) {
    const subscribe = useCallback((listener) => {
        const media = window.matchMedia(query);
        media.addEventListener("change", listener);

        return () => media.removeEventListener("change", listener);
    }, [query]);

    return useSyncExternalStore(subscribe, () => window.matchMedia(query).matches);
}
