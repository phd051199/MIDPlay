package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import midplay.MIDPlay;
import midplay.net.HttpTextOperation;
import midplay.net.PinterestApi;
import midplay.store.PinterestAccountsManager;
import midplay.ui.BaseList;
import midplay.ui.Navigator;
import midplay.util.Lang;

/** Pinterest accounts stored on the device: switch the active one, add another or remove one. */
public final class PinterestAccountsScreen extends BaseList {
  private final Vector accounts = new Vector();
  private final Command viewProfileCommand;
  private final Command addCommand;
  private final Command removeCommand;

  public PinterestAccountsScreen(Navigator navigator) {
    super(Lang.tr("pinterest.accounts"), navigator);
    viewProfileCommand = new Command(Lang.tr("pinterest.view_profile"), Command.SCREEN, 1);
    addCommand = new Command(Lang.tr("pinterest.add_account"), Command.SCREEN, 2);
    removeCommand = new Command(Lang.tr("pinterest.account_remove"), Command.SCREEN, 3);
    addCommand(viewProfileCommand);
    addCommand(addCommand);
    addCommand(removeCommand);
    reload();
  }

  protected void showNotify() {
    super.showNotify();
    reload();
  }

  protected void populateItems() {
    if (accounts.size() == 0) {
      append(Lang.tr("pinterest.accounts_empty"), null);
      return;
    }
    String active = PinterestAccountsManager.getInstance().getActiveToken();
    for (int i = 0; i < accounts.size(); i++) {
      String[] row = (String[]) accounts.elementAt(i);
      String label = accountLabel(accounts.elementAt(i));
      if (row[PinterestAccountsManager.ACCOUNT_TOKEN].equals(active)) {
        label = label + " " + Lang.tr("pinterest.account_active");
      }
      append(label, null);
    }
  }

  protected void handleSelection() {
    int index = getSelectedIndex();
    if (index < 0 || index >= accounts.size()) {
      return;
    }
    String[] row = (String[]) accounts.elementAt(index);
    PinterestAccountsManager.getInstance().setActive(row[PinterestAccountsManager.ACCOUNT_TOKEN]);
    reload();
    navigator.showAlert(
        Lang.tr("pinterest.account_switched", accountLabel(row)), AlertType.CONFIRMATION);
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == viewProfileCommand) {
      openSelectedProfile();
    } else if (c == addCommand) {
      navigator.forward(new PinterestLoginScreen(navigator));
    } else if (c == removeCommand) {
      removeSelected();
    }
  }

  private void openSelectedProfile() {
    int index = getSelectedIndex();
    if (index < 0 || index >= accounts.size()) {
      return;
    }
    String[] row = (String[]) accounts.elementAt(index);
    String user = row[PinterestAccountsManager.ACCOUNT_USER];
    if (user == null || user.length() == 0) {
      navigator.showAlert(Lang.tr("pinterest.account_unknown"), AlertType.INFO);
      return;
    }
    PinterestAccountsManager.getInstance().setActive(row[PinterestAccountsManager.ACCOUNT_TOKEN]);
    reload();
    navigator.forward(new PinterestUserScreen(navigator, user));
  }

  private void removeSelected() {
    int index = getSelectedIndex();
    if (index < 0 || index >= accounts.size()) {
      return;
    }
    final String[] row = (String[]) accounts.elementAt(index);
    navigator.showConfirmationAlert(
        Lang.tr("pinterest.account_remove_confirm", accountLabel(row)),
        new Runnable() {
          public void run() {
            navigator.dismissAlert();
            PinterestAccountsManager.getInstance().removeAccount(row[PinterestAccountsManager.ACCOUNT_TOKEN]);
            logoutOnServer(row[PinterestAccountsManager.ACCOUNT_TOKEN]);
            reload();
          }
        },
        AlertType.WARNING);
  }

  private void reload() {
    accounts.removeAllElements();
    Vector current = PinterestAccountsManager.getInstance().getAccounts();
    for (int i = 0; i < current.size(); i++) {
      accounts.addElement(current.elementAt(i));
    }
    refresh();
  }

  private static String accountLabel(Object account) {
    String[] row = (String[]) account;
    String user = row[PinterestAccountsManager.ACCOUNT_USER];
    if (user == null || user.length() == 0) {
      return Lang.tr("pinterest.account_unknown");
    }
    return user;
  }

  /** Best-effort: the local account is already gone even if the network call fails. */
  private static void logoutOnServer(String token) {
    if (token == null || token.length() == 0) {
      return;
    }
    MIDPlay.startOperation(new HttpTextOperation(PinterestApi.logoutUrl(token), new HttpTextOperation.Listener() {
      public void onText(String text) {}

      public void onError(Exception e) {}
    }));
  }
}
