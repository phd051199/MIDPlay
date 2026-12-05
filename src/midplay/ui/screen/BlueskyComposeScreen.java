package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextField;
import midplay.net.BlueskyApi;
import midplay.net.HttpTextOperation;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.util.Lang;

public final class BlueskyComposeScreen extends BaseForm {
  private final TextField textField;
  private HttpTextOperation op;
  public BlueskyComposeScreen(Navigator navigator) {
    super(Lang.tr("bluesky.post_action"), navigator);
    textField = new TextField(Lang.tr("bluesky.post_text"), "", 300, TextField.ANY);
    append(textField);
    addCommand(Commands.formSave());
  }
  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.formSave()) post();
  }
  private void post() {
    final String text = textField.getString() == null ? "" : textField.getString().trim();
    if (text.length() == 0) { navigator.showAlert(Lang.tr("common.required"), AlertType.WARNING); return; }
    if (op != null) op.stop();
    final String url = BlueskyApi.createPostUrl();
    final String body = BlueskyApi.createPostBody(text);
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable(){ public void run(){ if (op!=null) op.stop(); }});
    op = new HttpTextOperation(url, body, new HttpTextOperation.Listener() {
      public void onText(final String resp) { navigator.callSerially(new Runnable(){ public void run(){
        String err = BlueskyApi.parseError(resp); if (err.length()>0) { navigator.showAlert(err, AlertType.ERROR); return; }
        navigator.dismissAlert(); navigator.showAlert(Lang.tr("bluesky.posted"), AlertType.CONFIRMATION); navigator.back();
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    });
    op.start();
  }
}
