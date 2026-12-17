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
    FILE_LIST {
        @Override
        public Output run(List<Input> inputs) {
            String text = inputs.stream()
                    .map(input -> String.join("\t",
                            input.name(),
                            input.version() == null ? "" : "%d.%d".formatted(input.version() / 1000, input.version() % 1000),
                            input.uploader() == null ? "" : input.uploader(),
                            String.join(",", input.tags())))
                    .collect(Collectors.joining("\n", "file\tversion\tuploader\ttags\n", "\n"));
            return new Output("txt", "text/plain", text.getBytes(StandardCharsets.UTF_8));
        }
    };

    /** @param uploader 投稿者の表示名。いなければ null */
    public record Input(String name, Integer version, String uploader, List<String> tags) {}

    /** @param extension 出力するファイルの拡張子。名前は項目の件名から付ける */
    public record Output(String extension, String mimeType, byte[] content) {}

    public abstract Output run(List<Input> inputs) throws Exception;
}
