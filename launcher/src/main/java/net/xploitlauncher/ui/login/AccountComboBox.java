package net.xploitlauncher.ui.login;

import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.managers.ProfileManager;
import net.xploitlauncher.managers.ProfileManagerListener;
import net.xploitlauncher.managers.SwingProfileManagerListener;
import net.xploitlauncher.minecraft.auth.Account;
import net.xploitlauncher.minecraft.auth.Authenticator;
import net.xploitlauncher.minecraft.auth.AuthenticatorDatabase;
import net.xploitlauncher.minecraft.auth.AuthenticatorListener;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.block.Blockable;
import net.xploitlauncher.ui.listener.AuthUIListener;
import net.xploitlauncher.ui.loc.LocalizableComponent;
import net.xploitlauncher.ui.swing.AccountCellRenderer;
import net.xploitlauncher.ui.swing.extended.ExtendedComboBox;
import net.xploitlauncher.user.InvalidCredentialsException;
import net.xploitlauncher.user.User;
import net.minecraft.launcher.versions.ReleaseType;

import javax.swing.*;
import java.io.IOException;
import java.util.Collection;

@Slf4j
public class AccountComboBox extends ExtendedComboBox<Account<? extends User>> implements Blockable, LoginForm.LoginProcessListener, ProfileManagerListener, LocalizableComponent {
    private static final long serialVersionUID = 6618039863712810645L;
    private static final Account<? extends User> EMPTY = AccountCellRenderer.EMPTY;
    private static final Account<? extends User> MANAGE = AccountCellRenderer.MANAGE;
    private final ProfileManager manager;
    private final LoginForm loginForm;
    private final AuthenticatorListener<? super User> listener;
    private final MutableComboBoxModel<Account<? extends User>> model;
    private Account<? extends User> selectedAccount;
    boolean refreshing;

    AccountComboBox(LoginForm lf) {
        super(new AccountCellRenderer());
        loginForm = lf;
        model = getMutableModel();
        manager = XploitLauncher.getInstance().getProfileManager();
        manager.addListener(new SwingProfileManagerListener(this));
        listener = new AuthUIListener<User>(lf) {
            @Override
            public void onAuthPassingError(Authenticator<? extends User> auth, Throwable e) {
                if (e instanceof InvalidCredentialsException) {
                    //TLauncher.getInstance().getProfileManager().getAccountManager().getUserSet().remove(selectedAccount.getUser());
                    loginForm.pane.openAccountEditor();
                    loginForm.pane.accountManager.get().multipane.showTip("add-account-" +
                            (selectedAccount.getType() == Account.AccountType.ELY_LEGACY ? "ely" :
                                    selectedAccount.getType().name().toLowerCase(java.util.Locale.ROOT))
                    );
                }
                super.onAuthPassingError(auth, e);
            }
        };
        addItemListener(e -> {
            Account<? extends User> selected = (Account<? extends User>) getSelectedItem();
            if (selected != null && selected != AccountComboBox.EMPTY) {
                if (selected == AccountComboBox.MANAGE) {
                    if (selectedAccount != null && loginForm.pane.accountManager.isLoaded()) {
                        loginForm.pane.accountManager.get().list.select(selectedAccount);
                    }
                    loginForm.pane.openAccountEditor();
                    setSelectedIndex(0);
                } else {
                    selectedAccount = selected;
                    XploitLauncher.getInstance().getProfileManager().getAccountManager().getUserSet().select(selectedAccount == null ? null : selectedAccount.getUser(), false);
                    try {
                        XploitLauncher.getInstance().getProfileManager().saveProfiles();
                    } catch (IOException e1) {
                        log.warn("Could not save profiles", e1);
                    }
                }
            }
            updateAccount();
        });
    }

    private void updateAccount() {
        Account.AccountType type = Account.AccountType.PLAIN;
        if (!refreshing) {
            if (selectedAccount != null) {
                if (selectedAccount.getType() == Account.AccountType.ELY ||
                        selectedAccount.getType() == Account.AccountType.ELY_LEGACY) {
                    if (!loginForm.tlauncher.getLibraryManager().isRefreshing()) {
                        loginForm.tlauncher.getLibraryManager().asyncRefresh();
                    }
                }
                type = selectedAccount.getType();
            }
        }
        VersionComboBox.showVersionForType = type;
        loginForm.versions.comboBoxFilter.updateState();
    }

    public Account<? extends User> getAccount() {
        Account<? extends User> value = (Account<? extends User>) getSelectedItem();
        return value != null && !value.equals(EMPTY) ? value : null;
    }

    public void setAccount(Account<? extends User> account) {
        if (account != null) {
            if (!account.equals(getAccount())) {
                setSelectedItem(account);
            }
        }
    }

    public void loggingIn() throws LoginException {
        if (loginForm.versions.getVersion() != null &&
                loginForm.versions.getVersion().getAvailableVersion().getReleaseType() == ReleaseType.LAUNCHER) {
            return;
        }
        final Account<? extends User> account = getAccount();
        if (account == null) {
            loginForm.pane.openAccountEditor();
            Alert.showLocError("account.empty.error");
            throw new LoginException("Account list is empty!");
        } else if (!account.isFree()) {
            throw new LoginWaitException("Waiting for auth...", () -> Authenticator.instanceFor(account).pass(listener));
        }
    }

    public void loginFailed() {
    }

    public void loginSucceed() {
    }

    public void refreshAccounts(AuthenticatorDatabase db, Account<? extends User> select) {
        removeAllItems();
        selectedAccount = null;
        Collection<Account<? extends User>> list1 = db.getAccounts();
        if (list1.isEmpty()) {
            addItem(EMPTY);
        } else {
            refreshing = true;
            list1.forEach(model::addElement);

            for (Account<? extends User> account1 : list1) {
                if (select != null && select.equals(account1)) {
                    setSelectedItem(account1);
                    break;
                }
            }

            refreshing = false;
        }
        addItem(MANAGE);
        updateAccount();
    }

    public void updateLocale() {
        refreshAccounts(manager.getAuthDatabase(), getSelectedValue());
    }

    public void onAccountsRefreshed(AuthenticatorDatabase db) {
        refreshAccounts(db, null);
    }

    public void onProfilesRefreshed(ProfileManager pm) {
        refreshAccounts(pm.getAuthDatabase(), pm.getAccountManager().getUserSet().getSelected() == null ? null : new Account<>(pm.getAccountManager().getUserSet().getSelected()));
    }

    public void onProfileManagerChanged(ProfileManager pm) {
        refreshAccounts(pm.getAuthDatabase(), pm.getAccountManager().getUserSet().getSelected() == null ? null : new Account<>(pm.getAccountManager().getUserSet().getSelected()));
    }

    public void block(Object reason) {
        setEnabled(false);
    }

    public void unblock(Object reason) {
        setEnabled(true);
    }
}
