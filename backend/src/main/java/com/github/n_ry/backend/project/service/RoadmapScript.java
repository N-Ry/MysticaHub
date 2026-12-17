package com.github.n_ry.backend.project.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * ロードマップのスクリプトで選べる加工。前の項目の成果物から、1 つのファイルを作る。
 * 利用者が書いたコードは実行しない。バックエンドは DB の接続情報やワールドを扱うため、加工はここに用意したものに限る。
 */
public enum RoadmapScript {
    /** 仮の加工。本番の加工を用意するまで、実行から出力までの流れを確かめるために使う */
    FILE_LIST("txt") {
        @Override
        public Output run(List<Input> inputs) {
            String text = inputs.stream()
                    .flatMap(input -> input.files().stream().map(file -> String.join("\t",
                            input.name(),
                            file.name(),
                            file.version() == null ? "" : "%d.%d".formatted(file.version() / 1000, file.version() % 1000),
                            file.uploader() == null ? "" : file.uploader(),
                            String.join(",", file.tags()))))
                    .collect(Collectors.joining("\n", "input\tfile\tversion\tuploader\ttags\n", "\n"));
            return new Output("text/plain", text.getBytes(StandardCharsets.UTF_8));
        }
    };

    /** 項目に設定された入力と、つながっている項目から集めたファイル */
    public record Input(String name, List<File> files) {}

    /** @param uploader 投稿者の表示名。いなければ null */
    public record File(String name, Integer version, String uploader, List<String> tags) {}

    public record Output(String mimeType, byte[] content) {}

    private final String extension;

    RoadmapScript(String extension) {
        this.extension = extension;
    }

    /** 出力するファイルの拡張子。実行する前から、次につなげる項目を決めるために使う。名前は項目の件名から付ける */
    public String extension() {
        return extension;
    }

    public abstract Output run(List<Input> inputs) throws Exception;
}
