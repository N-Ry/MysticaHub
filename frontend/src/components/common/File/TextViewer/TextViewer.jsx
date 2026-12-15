import Editor from "@monaco-editor/react";
import {getEditorLanguage} from "../../../../utils/fileType.js";
import {useI18n} from "../../../../i18n/index.js";

const EDITOR_OPTIONS = {
    readOnly: true,
    domReadOnly: true,
    minimap: {enabled: false},
    wordWrap: "on",
    scrollBeyondLastLine: false,
    automaticLayout: true,
    // 端までスクロールしたら、ページ側のスクロールに切り替える
    scrollbar: {alwaysConsumeMouseWheel: false},
};

/** テキストの読み取り専用表示。高さは親要素に合わせる */
export default function TextViewer({fileName, text}) {
    const {t} = useI18n();
    return (
        <Editor
            height="100%"
            language={getEditorLanguage(fileName)}
            theme="vs-dark"
            value={text}
            options={EDITOR_OPTIONS}
            loading={t("common.loading")}
        />
    );
}
