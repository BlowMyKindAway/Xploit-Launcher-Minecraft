package net.xploitlauncher.user;

public interface MojangLikeUserFactory<M> {
    M createFromPayload(AuthlibUserPayload payload);
}
