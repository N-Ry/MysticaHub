export const CHUNK_SIZE = 16;
export const REGION_SIZE = 512;

/** 予約できる一辺の上限（ブロック） */
export const MAX_RANGE_SIZE = 1024;

export const DIMENSIONS = ["OVERWORLD", "THE_NETHER", "THE_END"];

const STATUS_VIEW = {
    RESERVED: {labelKey: "changes.statuses.reserved", variant: "neutral"},
    REJECTED: {labelKey: "changes.statuses.rejected", variant: "danger"},
    CHECKING: {labelKey: "changes.statuses.checking", variant: "warning"},
    SUBMITTED: {labelKey: "changes.statuses.submitted", variant: "warning"},
    APPROVED: {labelKey: "changes.statuses.approved", variant: "success"},
    MERGED: {labelKey: "changes.statuses.merged", variant: "success"},
    REVERTED: {labelKey: "changes.statuses.reverted", variant: "neutral"},
};

/** 申請の状態の表示。差し戻された申請は RESERVED に戻るため、確認日時で見分ける */
export function getStatusView(change) {
    const isRejected = change.status === "RESERVED" && change.reviewedAt;
    return STATUS_VIEW[isRejected ? "REJECTED" : change.status];
}

/** サーバーと同じく、2 点を含む範囲をチャンク単位に広げる（両端を含むブロック座標） */
export function toChunkRange({x1, z1, x2, z2}) {
    const start = (value) => Math.floor(value / CHUNK_SIZE) * CHUNK_SIZE;
    const end = (value) => start(value) + CHUNK_SIZE - 1;

    return {
        minX: start(Math.min(x1, x2)),
        minZ: start(Math.min(z1, z2)),
        maxX: end(Math.max(x1, x2)),
        maxZ: end(Math.max(z1, z2)),
    };
}

export function isOverlapping(a, b) {
    return a.minX <= b.maxX && b.minX <= a.maxX && a.minZ <= b.maxZ && b.minZ <= a.maxZ;
}

export function isTooLarge({minX, minZ, maxX, maxZ}) {
    return maxX - minX + 1 > MAX_RANGE_SIZE || maxZ - minZ + 1 > MAX_RANGE_SIZE;
}

/**
 * 選ばれたワールドのフォルダから、予約範囲を含む地形ファイルだけを取り出す。
 * ほかの場所やプレイヤーの情報は送らない。
 */
export function pickRegionFiles(files, change) {
    const pattern = new RegExp(
        `(?:^|/)dimensions/minecraft/${change.dimension.toLowerCase()}/(region|entities|poi)/r\\.(-?\\d+)\\.(-?\\d+)\\.mca$`,
    );
    const toRegion = (value) => Math.floor(value / REGION_SIZE);

    return files.flatMap((file) => {
        const match = pattern.exec(file.webkitRelativePath);
        if (!match || file.size === 0) return [];

        const [kind, x, z] = [match[1], Number(match[2]), Number(match[3])];
        const isInside = x >= toRegion(change.minX) && x <= toRegion(change.maxX)
            && z >= toRegion(change.minZ) && z <= toRegion(change.maxZ);

        return isInside ? [{kind, x, z, file}] : [];
    });
}

/** 別の作業用に書き出したワールドを選んでいないか */
export function isOtherWorkspace(files, change) {
    const match = /^mystica-(\d+)/.exec(files[0]?.webkitRelativePath ?? "");
    return match !== null && Number(match[1]) !== change.id;
}
