package net.xploitlauncher.user.minecraft.strategy.xb.auth;

import net.xploitlauncher.user.minecraft.strategy.MinecraftAuthenticationException;

public class XboxLiveAuthenticationException extends MinecraftAuthenticationException {
    public XboxLiveAuthenticationException(Throwable cause) {
        super(cause);
    }

    @Override
    public String getShortKey() {
        return "xbox_live_authentication";
    }
}
