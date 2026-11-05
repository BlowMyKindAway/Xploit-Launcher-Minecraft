package net.xploitlauncher.user;

import net.xploitlauncher.managed.ManagedListener;
import net.xploitlauncher.managed.ManagedSet;

public interface UserSetListener extends ManagedListener<User> {
    void userSetChanged(UserSet set);

    default void changedSet(ManagedSet<User> set) {
        userSetChanged((UserSet) set);
    }
}
