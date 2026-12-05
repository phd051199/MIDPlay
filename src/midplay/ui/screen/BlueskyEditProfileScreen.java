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

public final class BlueskyEditProfileScreen extends BaseForm {
  private final TextField nameField;
  private final TextField descField;
  private HttpTextOperation op;
  public BlueskyEditProfileScreen(Navigator navigator, String name, String desc) {
    super(Lang.tr("bluesky.edit_profile"), navigator);
    nameField = new TextField(Lang.tr("bluesky.display_name"), name == null ? "" : name, 64, TextField.ANY);
    descField = new TextField(Lang.tr("bluesky.description"), desc == null ? "" : desc, 256, TextField.ANY);
    append(nameField); append(descField);
    addCommand(Commands.formSave());
  }
  protected void handleCommand(Command c, Displayable d) { if (c == Commands.formSave()) save(); }
  private void save() {
    final String name = nameField.getString() == null ? "" : nameField.getString().trim();
    final String desc = descField.getString() == null ? "" : descField.getString().trim();
    if (op != null) op.stop();
    final String url = BlueskyApi.saveProfileUrl();
    final String body = BlueskyApi.saveProfileBody(name, desc);
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable(){ public void run(){ if (op!=null) op.stop(); }});
    op = new HttpTextOperation(url, body, new HttpTextOperation.Listener() {
      public void onText(final String resp) { navigator.callSerially(new Runnable(){ public void run(){
        String err = BlueskyApi.parseError(resp); if (err.length()>0) { navigator.showAlert(err, AlertType.ERROR); return; }
        navigator.dismissAlert(); navigator.showAlert(Lang.tr("pinterest.profile_saved"), AlertType.CONFIRMATION); navigator.back();
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    });
    op.start();
  }
}
