package net.xploitlauncher.ui.account;

import net.xploitlauncher.managers.AccountManager;
import net.xploitlauncher.minecraft.auth.Account;
import net.xploitlauncher.ui.scenes.AccountManagerScene;
import net.xploitlauncher.user.MojangAuth;
import net.xploitlauncher.user.MojangUser;

public class AccountMojangPane extends StandardAccountPane<MojangAuth, MojangUser> {
    public AccountMojangPane(AccountManagerScene scene, PaneMode mode) {
        super(scene, mode, Account.AccountType.MOJANG);
    }

    @Override
    protected String accountIcon() {
        return "logo-mojang";
    }

    @Override
    protected String forgotPasswordUrl() {
        return "https://account.mojang.com/password";
    }

    @Override
    protected MojangAuth standardAuth() {
        return AccountManager.getMojangAuth();
    }
}
