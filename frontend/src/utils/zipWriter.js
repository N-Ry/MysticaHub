/*
 * 無圧縮の ZIP を、全体をメモリに載せずに少しずつ組み立てる。
 * 4GB や 65535 件を超える場合は ZIP64 の形式にする（1 ファイルは 4GB 未満に限る）。
 */
const LIMIT_16 = 0xffff;
const LIMIT_32 = 0xffffffff;

const LOCAL_HEADER_SIZE = 30;
const CENTRAL_HEADER_SIZE = 46;
const ZIP64_OFFSET_SIZE = 12;
const END_SIZE = 22;
const ZIP64_END_SIZE = 56 + 20;

const UTF8_NAMES = 0x0800;
const DOS_DATE = 0x21; // 1980-01-01。更新日時は使わないため固定する

const encoder = new TextEncoder();

const CRC_TABLE = Uint32Array.from({length: 256}, (_, value) => {
    for (let bit = 0; bit < 8; bit++) {
        value = value & 1 ? (value >>> 1) ^ 0xedb88320 : value >>> 1;
    }
    return value;
});

function crc32(bytes) {
    let crc = -1;
    for (let i = 0; i < bytes.length; i++) {
        crc = CRC_TABLE[(crc ^ bytes[i]) & 0xff] ^ (crc >>> 8);
    }
    return ~crc >>> 0;
}

/** [バイト数, 値] の並びを、リトルエンディアンで詰める */
function pack(...fields) {
    const view = new DataView(new ArrayBuffer(fields.reduce((sum, [size]) => sum + size, 0)));
    let position = 0;
    for (const [size, value] of fields) {
        if (size === 2) view.setUint16(position, value, true);
        else if (size === 4) view.setUint32(position, value, true);
        else view.setBigUint64(position, BigInt(value), true);
        position += size;
    }
    return new Uint8Array(view.buffer);
}

const needsZip64End = (count, offset, size) => count >= LIMIT_16 || offset >= LIMIT_32 || size >= LIMIT_32;

/** 組み立てる前に、ZIP の大きさ（バイト）を求める。@param entries {name, file} の配列 */
export function getZipSize(entries) {
    let offset = 0;
    let centralSize = 0;
    for (const {name, file} of entries) {
        const nameSize = encoder.encode(name).length;
        centralSize += CENTRAL_HEADER_SIZE + nameSize + (offset >= LIMIT_32 ? ZIP64_OFFSET_SIZE : 0);
        offset += LOCAL_HEADER_SIZE + nameSize + file.size;
    }
    return offset + centralSize + END_SIZE
        + (needsZip64End(entries.length, offset, centralSize) ? ZIP64_END_SIZE : 0);
}

/** ZIP の中身を先頭から順に返す。@param entries {name, file} の配列 */
export async function* createZip(entries) {
    const central = [];
    let offset = 0;

    for (const {name, file} of entries) {
        const nameBytes = encoder.encode(name);
        const data = new Uint8Array(await file.arrayBuffer());
        // 申告した大きさとずれると、サーバーで必ず失敗する
        if (data.length !== file.size) throw new Error(`File changed while reading: ${name}`);

        // ローカルヘッダーと一覧で共通の部分（フラグ 〜 名前の長さ）
        const common = [
            [2, UTF8_NAMES], [2, 0], [2, 0], [2, DOS_DATE],
            [4, crc32(data)], [4, data.length], [4, data.length], [2, nameBytes.length],
        ];
        const isFar = offset >= LIMIT_32;
        const version = isFar ? 45 : 20;

        central.push(
            pack(
                [4, 0x02014b50], [2, version], [2, version], ...common,
                [2, isFar ? ZIP64_OFFSET_SIZE : 0], [2, 0], [2, 0], [2, 0], [4, 0],
                [4, isFar ? LIMIT_32 : offset],
            ),
            nameBytes,
        );
        if (isFar) central.push(pack([2, 1], [2, 8], [8, offset]));

        yield pack([4, 0x04034b50], [2, 20], ...common, [2, 0]);
        yield nameBytes;
        yield data;
        offset += LOCAL_HEADER_SIZE + nameBytes.length + data.length;
    }

    const count = entries.length;
    const centralSize = central.reduce((sum, bytes) => sum + bytes.length, 0);
    yield* central;

    if (needsZip64End(count, offset, centralSize)) {
        yield pack(
            [4, 0x06064b50], [8, 44], [2, 45], [2, 45], [4, 0], [4, 0],
            [8, count], [8, count], [8, centralSize], [8, offset],
        );
        yield pack([4, 0x07064b50], [4, 0], [8, offset + centralSize], [4, 1]);
    }
    yield pack(
        [4, 0x06054b50], [2, 0], [2, 0],
        [2, Math.min(count, LIMIT_16)], [2, Math.min(count, LIMIT_16)],
        [4, Math.min(centralSize, LIMIT_32)], [4, Math.min(offset, LIMIT_32)], [2, 0],
    );
}
