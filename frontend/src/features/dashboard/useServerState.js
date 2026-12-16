import {useCallback, useEffect, useState} from "react";
import {fetchServerMetrics, fetchServerStatus} from "../../api/serverApi.js";

const POLL_INTERVAL_MS = 10000;
const INITIAL_STATE = {status: "CHECKING", operation: "NONE", metrics: null, failed: false};

/** サーバーの状態を定期的に取得する。metrics は稼働中だけ入る */
export function useServerState() {
    const [server, setServer] = useState(INITIAL_STATE);

    useEffect(() => {
        let ignore = false;

        async function sync() {
            try {
                const {status, operation} = await fetchServerStatus();
                // 使用量が取れなくても、状態は表示する
                const metrics = status === "ONLINE" ? await fetchServerMetrics().catch(() => null) : null;
                if (!ignore) setServer({status, operation, metrics, failed: false});
            } catch {
                // 繰り返し取得するため、通知は出さずカードの中で知らせる
                if (!ignore) setServer({...INITIAL_STATE, failed: true});
            }
        }

        sync();
        const intervalId = setInterval(sync, POLL_INTERVAL_MS);

        return () => {
            ignore = true;
            clearInterval(intervalId);
        };
    }, []);

    /** 操作した直後に、次の取得を待たず表示へ反映する */
    const updateServer = useCallback((changes) => setServer((current) => ({...current, ...changes})), []);

    return [server, updateServer];
}
