package com.internmeet.web.user;

public final class TestUsers {

    private TestUsers() {
    }

    public static User user(long id, Role role) {
        User user = new User("user" + id + "@test.com", "Kullanıcı " + id, "hash", role);
        user.setId(id);
        return user;
    }
}
