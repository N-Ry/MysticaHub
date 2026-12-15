import {createZip, getZipSize} from "./zipWriter.js";

const LEVEL_DAT = "level.dat";

/** サーバー側のものを残すため送らないもの。サーバーの ProposedWorld と揃える */
const EXCLUDED = new Set(["players", "playerdata", "advancements", "stats", "datapacks", "session.lock"]);

const depth = (path) => path.split("/").length;

/**
 * 選ばれたフォルダの中のワールドを、ZIP として送れる形にする。ワールドが 1 つに決まらなければ null。
 * 一番浅い場所にある level.dat のフォルダを、ワールドとみなす。
 */
export function fromFolder(files) {
    const roots = files.map((file) => file.webkitRelativePath)
        .filter((path) => path.endsWith(`/${LEVEL_DAT}`))
        .map((path) => path.slice(0, -LEVEL_DAT.length))
        .sort((a, b) => depth(a) - depth(b));
    if (roots.length === 0 || (roots.length > 1 && depth(roots[0]) === depth(roots[1]))) return null;

    const root = roots[0];
    const name = root.split("/").at(-2);
    const entries = files.flatMap((file) => {
        const path = file.webkitRelativePath;
        if (!path.startsWith(root)) return [];

        const inner = path.slice(root.length);
        return EXCLUDED.has(inner.split("/")[0].toLowerCase()) ? [] : [{name: `${name}/${inner}`, file}];
    });

    return {name, count: entries.length, size: getZipSize(entries), read: () => readFolder(entries)};
}

/** 手元で圧縮した ZIP を、そのまま送る */
export function fromZip(file) {
    return {
        name: file.name,
        size: file.size,
        async* read() {
            yield file;
        },
    };
}

async function* readFolder(entries) {
    try {
        yield* createZip(entries);
    } catch (cause) {
        // 選んだ後にファイルが変わると、ブラウザは読み取りを断る
        throw Object.assign(new Error("World file is unreadable", {cause}), {code: "UNREADABLE_FILE"});
    }
}
