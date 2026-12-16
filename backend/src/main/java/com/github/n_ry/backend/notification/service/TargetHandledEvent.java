package com.github.n_ry.backend.notification.service;

import com.github.n_ry.backend.notification.model.NotificationType.Target;

/** 誰かが対応したか、対象が無くなった。同じ対象への対応を求める通知は、ほかの人の分も既読になる */
public record TargetHandledEvent(Target target, Long targetId) {}
