import {createZip} from "./zipWriter.js";

/** nginx とバックエンドの上限（100MB）に、送信時に付く分の余裕を残した大きさ */
const MAX_SIZE = 99 * 1024 * 1024;

const fail = (code) => Object.assign(new Error(`Invalid data pack: ${code}`), {code});

/** 選ばれたフォルダを「フォルダの名前.zip」にする */
export async function zipDatapackFolder(files) {
    const root = files[0].webkitRelativePath.split("/")[0];
    const entries = files.map((file) => ({name: file.webkitRelativePath.slice(root.length + 1), file}))
        // .git や .DS_Store など、編集用のものは送らない
        .filter(({name}) => !name.split("/").some((part) => part.startsWith(".")));

    if (!entries.some(({name}) => name === "pack.mcmeta")) throw fail("INVALID_DATAPACK");
    requireSize(entries.reduce((sum, {file}) => sum + file.size, 0));

    const parts = [];
    for await (const part of createZip(entries)) parts.push(part);
    const zip = new File(parts, `${root}.zip`, {type: "application/zip"});
    requireSize(zip.size);
    return zip;
}

export function requireSize(size) {
    if (size > MAX_SIZE) throw fail("TOO_LARGE");
}
