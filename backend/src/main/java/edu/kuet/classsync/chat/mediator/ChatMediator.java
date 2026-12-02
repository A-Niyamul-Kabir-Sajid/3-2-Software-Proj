package edu.kuet.classsync.chat.mediator;

import edu.kuet.classsync.chat.dto.OnlineUsersResponse;
import edu.kuet.classsync.user.entity.User;

public interface ChatMediator {
    void send(User sender, String content);

    void join(User user);

    void leave(User user);

    OnlineUsersResponse onlineUsers();
}
