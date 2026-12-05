package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextField;
import midplay.net.BlueskyApi;
import midplay.net.HttpTextOperation;
import midplay.store.BlueskyAccountsManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.util.Lang;

public final class BlueskyLoginScreen extends BaseForm {
  private final TextField idField;
  private final TextField passField;
  private final Command loginCommand;
  private HttpTextOperation op;

  public BlueskyLoginScreen(Navigator navigator) {
    super(Lang.tr("bluesky.login_title"), navigator);
    idField = new TextField(Lang.tr("bluesky.handle_or_email"), "", 128, TextField.ANY);
    passField = new TextField(Lang.tr("bluesky.app_password"), "", 128, TextField.PASSWORD);
    append(idField); append(passField);
    loginCommand = new Command(Lang.tr("pinterest.login_action"), Command.OK, 1);
    addCommand(loginCommand);
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == loginCommand) doLogin();
  }

  private void doLogin() {
    final String id = idField.getString() == null ? "" : idField.getString().trim();
    final String pw = passField.getString() == null ? "" : passField.getString();
    if (id.length() == 0 || pw.length() == 0) { navigator.showAlert(Lang.tr("pinterest.login_missing"), AlertType.WARNING); return; }
    if (op != null) op.stop();
    final String url = BlueskyApi.loginUrl();
    final String body = BlueskyApi.loginBody(id, pw);
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable(){ public void run(){ if (op!=null) op.stop(); }});
    op = new HttpTextOperation(url, body, new HttpTextOperation.Listener() {
      public void onText(final String text) { navigator.callSerially(new Runnable(){ public void run(){
        String err = BlueskyApi.parseError(text);
        if (err.length()>0) { navigator.showAlert(err, AlertType.ERROR); return; }
        String token = BlueskyApi.parseToken(text);
        String handle = BlueskyApi.parseHandle(text);
        if (token.length()==0) { navigator.showAlert(Lang.tr("pinterest.login_bad_response"), AlertType.ERROR); return; }
        if (handle.length()==0) handle = id;
        BlueskyAccountsManager.getInstance().addAccount(token, handle, "");
        navigator.dismissAlert();
        navigator.showAlert(Lang.tr("pinterest.logged_in_as") + " " + handle, AlertType.CONFIRMATION);
        navigator.back();
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    });
    op.start();
  }
}
