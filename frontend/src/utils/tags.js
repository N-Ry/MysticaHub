// 選択肢に最初から出すタグ。ほかのタグも、入力して指定できる
const COMMON_TAGS = ["model", "animation", "texture"];

/** MultiSelectForm で使う {value, label} 形式。ファイルに付いているタグと見比べられるよう、翻訳せずに表示する */
export const toTagOption = (tag) => ({value: tag, label: tag});

export const COMMON_TAG_OPTIONS = COMMON_TAGS.map(toTagOption);
