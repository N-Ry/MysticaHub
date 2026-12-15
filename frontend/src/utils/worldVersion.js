/** 「26.1.2 (4790)」の形にする。同じ名前の開発版も見分けられるよう、データ形式の番号を添える */
export const formatWorldVersion = ({name, dataVersion}) => name ? `${name} (${dataVersion})` : String(dataVersion);
