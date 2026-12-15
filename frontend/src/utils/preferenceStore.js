/**
 * localStorage に保存する設定値。React 外（エラーメッセージの生成など）からも参照できるように、
 * Context ではなく購読できるストアにしている。
 */
export function createPreferenceStore(key, allowedValues, getDefault) {
    const saved = localStorage.getItem(key);
    let value = allowedValues.includes(saved) ? saved : getDefault();
    const listeners = new Set();

    return {
        get: () => value,
        set(nextValue) {
            if (!allowedValues.includes(nextValue) || nextValue === value) return;

            value = nextValue;
            localStorage.setItem(key, nextValue);
            listeners.forEach((listener) => listener());
        },
        subscribe(listener) {
            listeners.add(listener);
            return () => listeners.delete(listener);
        },
    };
}
