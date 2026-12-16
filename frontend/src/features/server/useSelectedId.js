import {useState} from "react";
import {useLocation} from "react-router-dom";

/**
 * 詳細を開いている対象の ID。通知などから「?change=12」の形で開かれたら、それを選ぶ。
 * 表示中に開かれた場合は手元の一覧が古いことがあるため、requestKey が変わったら取り直す。
 */
export function useSelectedId(param) {
    const {key, search} = useLocation();
    const requestedId = Number(new URLSearchParams(search).get(param)) || null;
    const [selectedId, setSelectedId] = useState(requestedId);
    const [locationKey, setLocationKey] = useState(key);
    const [requestKey, setRequestKey] = useState(key);

    // 同じ通知をもう一度押したときも開くよう、URL ではなく移動ごとに変わる key で見分ける
    if (key !== locationKey) {
        setLocationKey(key);
        setSelectedId(requestedId);
        if (requestedId) setRequestKey(key);
    }

    return {selectedId, setSelectedId, requestKey};
}
