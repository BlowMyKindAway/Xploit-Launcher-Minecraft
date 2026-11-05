package net.xploitlauncher.user.minecraft.strategy.preq.create;

public interface ProfileCreatorUserInterface {
    String requestProfileName();

    void showProfileUnavailableMessage(String profileName);
}
