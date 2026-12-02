package edu.kuet.classsync.chat.dto;

import java.util.List;

public record OnlineUsersResponse(List<OnlineUser> online) {

    public record OnlineUser(Long id, String name) { }
}
