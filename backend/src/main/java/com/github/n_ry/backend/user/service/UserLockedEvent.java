package com.github.n_ry.backend.user.service;

/** アカウントがロックされたことを知らせる */
public record UserLockedEvent(String email) {
}
