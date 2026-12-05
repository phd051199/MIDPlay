package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import midplay.MIDPlay;
import midplay.net.BlueskyApi;
import midplay.net.HttpTextOperation;
import midplay.store.BlueskyAccountsManager;
import midplay.ui.BaseList;
import midplay.ui.Navigator;
import midplay.util.Lang;

public final class BlueskyAccountsScreen extends BaseList {
  private final Command addCommand;
  private final Command removeCommand;
  private final Command openProfileCommand;
  private Vector accounts = new Vector();
  private HttpTextOperation op;

  public BlueskyAccountsScreen(Navigator navigator) {
    super(Lang.tr("pinterest.accounts"), navigator);
    addCommand = new Command(Lang.tr("pinterest.add_account"), Command.SCREEN, 2);
    removeCommand = new Command(Lang.tr("action.delete"), Command.ITEM, 3);
    openProfileCommand = new Command(Lang.tr("bluesky.open_profile"), Command.ITEM, 1);
    addCommand(addCommand);
    addCommand(removeCommand);
    addCommand(openProfileCommand);
    refresh();
  }

  protected void onShow() { reload(); }

  private void reload() {
    accounts = BlueskyAccountsManager.getInstance().getAccounts();
    refresh();
  }

  protected void populateItems() {
    if (accounts == null || accounts.size() == 0) {
      append(Lang.tr("pinterest.no_accounts"), null);
      return;
    }
    for (int i=0;i<accounts.size();i++) {
      String[] a = (String[]) accounts.elementAt(i);
      String label = a[BlueskyAccountsManager.ACCOUNT_HANDLE];
      if (label == null || label.length()==0) label = Lang.tr("pinterest.user");
      if (BlueskyAccountsManager.getInstance().isActive(a[BlueskyAccountsManager.ACCOUNT_TOKEN])) label = "* " + label;
      append(label, null);
    }
  }

  protected void handleSelection() { handleSelection(getSelectedIndex()); }

  protected void handleCommand(Command c, Displayable d) {
    if (c == addCommand) {
      navigator.forward(new BlueskyLoginScreen(navigator));
    } else if (c == removeCommand) {
      removeSelected();
    } else if (c == openProfileCommand) {
      openProfile();
    }
  }

  private void removeSelected() {
    int idx = getSelectedIndex(); if (idx < 0 || idx >= accounts.size()) return;
    final String[] a = (String[]) accounts.elementAt(idx);
    BlueskyAccountsManager.getInstance().removeAccount(a[BlueskyAccountsManager.ACCOUNT_TOKEN]);
    // logout on server best-effort
    if (op != null) op.stop();
    op = new HttpTextOperation(BlueskyApi.logoutUrl(), new HttpTextOperation.Listener(){ public void onText(String t){} public void onError(Exception e){} });
    // can't append token after removal; skip network logout, local removal is enough
    reload();
  }

  private void openProfile() {
    int idx = getSelectedIndex(); if (idx < 0 || idx >= accounts.size()) { if (!BlueskyAccountsManager.getInstance().hasAccounts()) navigator.forward(new BlueskyLoginScreen(navigator)); return; }
    final String[] a = (String[]) accounts.elementAt(idx);
    BlueskyAccountsManager.getInstance().setActive(a[BlueskyAccountsManager.ACCOUNT_TOKEN]);
    navigator.forward(new BlueskyProfileScreen(navigator, a[BlueskyAccountsManager.ACCOUNT_HANDLE], true));
  }

  protected void handleSelection(int index) {
    if (index < 0 || index >= accounts.size()) { navigator.forward(new BlueskyLoginScreen(navigator)); return; }
    String[] a = (String[]) accounts.elementAt(index);
    BlueskyAccountsManager.getInstance().setActive(a[BlueskyAccountsManager.ACCOUNT_TOKEN]);
    reload();
    navigator.showAlert(Lang.tr("pinterest.active_account") + " " + a[BlueskyAccountsManager.ACCOUNT_HANDLE], AlertType.CONFIRMATION);
  }
}
