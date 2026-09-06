package com.github.n_ry.backend.dashboard.service;

import com.github.n_ry.backend.dashboard.Repository.LoginMessageRepository;
import com.github.n_ry.backend.dashboard.model.LoginMessage;
import com.github.n_ry.backend.api.gemini.GeminiService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class LoginMessageService {
    private final LoginMessageRepository messageRepository;
    private final GeminiService gemini;

    public LoginMessageService(LoginMessageRepository messageRepository, GeminiService gemini) {
        this.messageRepository = messageRepository;
        this.gemini = gemini;
    }

    public List<LoginMessage> getRandomMessage(int limit) {
        return messageRepository.findRandomMessage(limit);
    }

    @Scheduled(cron = "0 0 0 * * ?")
    public void replenishMessagePool() {
        String prompt =
                "# 役割\n" +
                "あなたは、Mysticaプロジェクトの創作・管理用Webアプリケーション「MysticaHub」のAIアシスタントです。\n" +
                "# 目的\n" +
                "ユーザーが「MysticaHub」にログインした直後に、画面上に表示する明るい歓迎メッセージ（ウェルカムメッセージ）を40個作成してください。\n" +
                "\n" +
                "# メッセージの要件\n" +
                "・MysticaHubの世界観や機能（作成・管理）を想起させる、明るく前向きなトーンにしてください。\n" +
                "・バリエーションを豊かにし、それぞれのメッセージでできるだけ異なる表現や切り口を使用してください。\n" +
                "\n" +
                "# 出力フォーマットの厳守\n" +
                "・合計で20個のメッセージを出力してください。\n" +
                "・1行につき「1文（1メッセージ）」のみを出力してください。\n" +
                "・番号（1., 2. など）や記号（・、* など）は絶対に含めないでください。";

        try {
            String response = gemini.generate(prompt);

            if (response != null && !response.isBlank()) {
                messageRepository.deleteAll();

                // 改行コードで分割して1文ずつDBのプールに保存
                String[] lines = response.split("\r?\n");

                for (String line : lines) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty()) {
                        messageRepository.save(new LoginMessage(trimmed));
                    }
                }

                System.out.println(
                        "--- プールに " + lines.length + " 件のメッセージを追加しました ---"
                );
            }
        } catch (Exception e) {
            System.err.println(
                    "メッセージプールの補充中にエラーが発生しました: " + e.getMessage()
            );
        }
    }
}
