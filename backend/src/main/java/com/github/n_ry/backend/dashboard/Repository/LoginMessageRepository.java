package com.github.n_ry.backend.dashboard.Repository;

import com.github.n_ry.backend.dashboard.model.LoginMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface LoginMessageRepository extends JpaRepository<LoginMessage, Long> {
    @Query(value = "SELECT * FROM login_message_pool ORDER BY RANDOM() LIMIT :limit", nativeQuery = true)
    List<LoginMessage> findRandomMessage(int limit);
}
