const IMAGE_MIME_BY_EXTENSION = {
    jpg: "image/jpeg",
    jpeg: "image/jpeg",
    png: "image/png",
    gif: "image/gif",
    webp: "image/webp",
};

const MODEL_MIME_BY_EXTENSION = {
    glb: "model/gltf-binary",
    gltf: "model/gltf+json",
};

// テキストとして扱う拡張子と、Monaco エディターの言語 ID
const EDITOR_LANGUAGE_BY_EXTENSION = {
    txt: "plaintext",
    log: "plaintext",
    csv: "plaintext",
    md: "markdown",
    json: "json",
    mcmeta: "json",
    yml: "yaml",
    yaml: "yaml",
    toml: "ini",
    ini: "ini",
    cfg: "ini",
    conf: "ini",
    properties: "ini",
    xml: "xml",
    svg: "xml",
    html: "html",
    css: "css",
    js: "javascript",
    jsx: "javascript",
    ts: "typescript",
    tsx: "typescript",
    java: "java",
    py: "python",
    sql: "sql",
    sh: "shell",
    bat: "bat",
    ps1: "powershell",
};

const TEXT_MIME_TYPES = [
    "application/json",
    "application/xml",
    "application/yaml",
    "application/x-yaml",
    "application/javascript",
    "application/sql",
    "image/svg+xml",
];

/** プレビューできる拡張子の一覧（<input type="file"> の accept 用） */
export const PREVIEWABLE_EXTENSIONS = [
    ...Object.keys(IMAGE_MIME_BY_EXTENSION),
    "pdf",
    ...Object.keys(MODEL_MIME_BY_EXTENSION),
    ...Object.keys(EDITOR_LANGUAGE_BY_EXTENSION),
].map((extension) => `.${extension}`).join(",");

function getExtension(fileName) {
    return fileName?.split(".").pop()?.toLowerCase();
}

/** Monaco エディターで使う言語 ID を拡張子から返す */
export function getEditorLanguage(fileName) {
    return EDITOR_LANGUAGE_BY_EXTENSION[getExtension(fileName)] ?? "plaintext";
}

/**
 * プレビューの種類（image / pdf / model / text）と、表示に使う MIME タイプを返す。非対応なら null。
 * MIME タイプが未設定・不正確なファイルもあるため、判別できない場合は拡張子で判定する。
 */
export function getPreviewType({name, mimeType}) {
    if (Object.values(IMAGE_MIME_BY_EXTENSION).includes(mimeType)) return {kind: "image", mimeType};
    if (Object.values(MODEL_MIME_BY_EXTENSION).includes(mimeType)) return {kind: "model", mimeType};
    if (mimeType === "application/pdf") return {kind: "pdf", mimeType};
    if (mimeType?.startsWith("text/") || TEXT_MIME_TYPES.includes(mimeType)) return {kind: "text", mimeType};

    const extension = getExtension(name);

    if (extension in IMAGE_MIME_BY_EXTENSION) return {kind: "image", mimeType: IMAGE_MIME_BY_EXTENSION[extension]};
    if (extension in MODEL_MIME_BY_EXTENSION) return {kind: "model", mimeType: MODEL_MIME_BY_EXTENSION[extension]};
    if (extension === "pdf") return {kind: "pdf", mimeType: "application/pdf"};
    if (extension in EDITOR_LANGUAGE_BY_EXTENSION) return {kind: "text", mimeType: "text/plain"};

    return null;
}

/** テキストファイルを読み込む。UTF-8 として読めない場合は Shift_JIS とみなす */
export async function readText(blob) {
    const buffer = await blob.arrayBuffer();

    try {
        return new TextDecoder("utf-8", {fatal: true}).decode(buffer);
    } catch {
        return new TextDecoder("shift_jis").decode(buffer);
    }
}

const MAX_UPLOAD_SIZE = 20 * 1024 * 1024; // 20MB

/** アップロードできないファイルなら、理由を表す翻訳キーを返す。できるなら null */
export function getUploadErrorKey(file) {
    if (getPreviewType({name: file.name, mimeType: file.type}) === null) {
        return "upload.typeNotAllowed";
    }
    if (file.size > MAX_UPLOAD_SIZE) {
        return "upload.tooLarge";
    }
    return null;
}
