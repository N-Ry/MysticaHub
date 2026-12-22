package com.github.n_ry.backend.storage.dto;

import java.util.List;

/** 同じファイルの版の一覧。閲覧できない版は含めない */
public record FileVersionsResponse(
        boolean canAddVersion,  // リクエストしたユーザーが新しい版を投稿できるか
        List<FileResponse> versions
) {}
