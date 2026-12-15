export function formatBytes(bytes, decimals = 2) {
    if (!+bytes) return '0 Bytes';
    const k = 1024;
    const dm = decimals < 0 ? 0 : decimals;
    const sizes = ['Bytes', 'KB', 'MB', 'GB', 'TB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return `${parseFloat((bytes / Math.pow(k, i)).toFixed(dm))} ${sizes[i]}`;
}

// 1000 単位でメジャー/マイナーを表す（例: 1002 → ver. 1.2）
export function formatVersion(version) {
    return `ver. ${Math.trunc(version / 1000)}.${Math.trunc(version % 1000)}`;
}

/** Blob をブラウザのダウンロードとして保存する */
export function saveBlob(blob, fileName) {
    const objectUrl = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = objectUrl;
    link.download = fileName;
    link.click();
    // ダウンロード開始前に無効化されないよう、解放を遅らせる
    setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
}
