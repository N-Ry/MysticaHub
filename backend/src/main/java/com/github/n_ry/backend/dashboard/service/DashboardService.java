package com.github.n_ry.backend.dashboard.service;

import com.github.n_ry.backend.dashboard.dto.DashboardResponse;
import com.github.n_ry.backend.dashboard.model.LoginMessage;
import com.github.n_ry.backend.user.UserService;
import org.springframework.stereotype.Service;

@Service
public class DashboardService {
    private final LoginMessageService messageService;

    public DashboardService(LoginMessageService messageService) {
        this.messageService = messageService;
    }

    public DashboardResponse getDashboard() {
        LoginMessage message = messageService.getRandomMessage(1).getFirst();

        return new DashboardResponse(
                message.getMessage()
        );
    }
}
