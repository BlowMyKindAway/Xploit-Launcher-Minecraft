package net.xploitlauncher.minecraft.auth;

import net.xploitlauncher.user.AuthException;
import net.xploitlauncher.user.User;

import java.io.IOException;

public interface AuthExecutor<U extends User> {
    Account<U> pass() throws AuthException, IOException;
}
