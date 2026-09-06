import {useState} from "react";

const isEqual = (a, b) => {
    if (a === b) return true;
    if (typeof a !== 'object' || a === null || typeof b !== 'object' || b === null) return false;

    const keysA = Object.keys(a);
    const keysB = Object.keys(b);
    if (keysA.length !== keysB.length) return false;

    for (const key of keysA) {
        if (!keysB.includes(key) || !isEqual(a[key], b[key])) return false;
    }
    return true;
};

export function useInputState(initialValue) {
    const [value, setValue] = useState(initialValue);
    const hasValue = () => {
        if (typeof value === 'object' && value !== null) {
            if (Array.isArray(value)) {
                return value.length > 0; // 配列なら要素数が0より大きければtrue
            }
            // オブジェクトの場合（必要に応じて拡張可能）
            return Object.keys(value).some(key => !isEqual(value[key], initialValue[key]));
        }
        // 文字列、数値、真偽値などのプリミティブな値の場合
        return value !== initialValue;
    };

    return {
        value,
        setValue,
        clear: () => setValue(initialValue),
        hasValue
    };
}
