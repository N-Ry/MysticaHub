package com.github.n_ry.backend.auth.service;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** 登録や、名前の作成・変更を受け付けられない理由 */
@Getter
public class AccountException extends RuntimeException {
    public enum Code {
        EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT),
        /** 使われているか、予約されている */
        USERNAME_UNAVAILABLE(HttpStatus.CONFLICT),
        /** 一度決めたユーザーネームは変更できない */
        USERNAME_ALREADY_SET(HttpStatus.CONFLICT),
        INVALID_USERNAME(HttpStatus.BAD_REQUEST),
        INVALID_DISPLAY_NAME(HttpStatus.BAD_REQUEST),
        INVALID_BIO(HttpStatus.BAD_REQUEST),
        INVALID_MINECRAFT_NAME(HttpStatus.BAD_REQUEST),
        INVALID_LINK(HttpStatus.BAD_REQUEST),
        INVALID_AVATAR(HttpStatus.BAD_REQUEST);

        private final HttpStatus status;

        Code(HttpStatus status) {
            this.status = status;
        }

        public HttpStatus status() {
            return status;
        }
    }

    private final Code code;

    public AccountException(Code code) {
        super(code.name());
        this.code = code;
    }
}
