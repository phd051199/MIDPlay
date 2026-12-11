package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.ChoiceGroup;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.rms.RecordStoreException;
import midplay.store.Configuration;
import midplay.store.SettingsManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.util.Lang;

/** YouTube-only settings: the country used for searches. */
public final class YoutubeSettingsScreen extends BaseForm {
  private final SettingsManager settings = SettingsManager.getInstance();
  private final String[] regionCodes = Configuration.YOUTUBE_REGION_CODES;
  private final ChoiceGroup regionGroup;
  private final String savedRegion;

  public YoutubeSettingsScreen(Navigator navigator) {
    super(Lang.tr("youtube.settings_title"), navigator);
    savedRegion = settings.getYoutubeRegion();
    regionGroup = new ChoiceGroup(Lang.tr("youtube.region"), ChoiceGroup.POPUP);
    regionGroup.append(Lang.tr("youtube.region_auto"), null);
    for (int i = 1; i < regionCodes.length; i++) {
      regionGroup.append(
          Configuration.YOUTUBE_REGION_NAMES[i] + " (" + regionCodes[i] + ")", null);
    }
    regionGroup.setSelectedIndex(regionIndex(savedRegion), true);
    append(regionGroup);
    addCommand(Commands.formSave());
    addCommand(Commands.playerNowPlaying());
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.formSave()) {
      save();
    } else if (c == Commands.playerNowPlaying()) {
      PlayerNavHelper.showNowPlaying(navigator);
    }
  }

  protected boolean onBackPressed() {
    if (savedRegion.equals(selectedRegion())) {
      return false;
    }
    navigator.showConfirmationAlert(
        Lang.tr("confirm.discard_changes"),
        new Runnable() {
          public void run() {
            navigator.back();
          }
        },
        AlertType.WARNING);
    return true;
  }

  private int regionIndex(String code) {
    for (int i = 0; i < regionCodes.length; i++) {
      if (regionCodes[i].equals(code)) {
        return i;
      }
    }
    return 0;
  }

  private String selectedRegion() {
    int index = regionGroup.getSelectedIndex();
    if (index < 0 || index >= regionCodes.length) {
      return Configuration.DEFAULT_YOUTUBE_REGION;
    }
    return regionCodes[index];
  }

  private void save() {
    try {
      settings.saveYoutubeRegion(selectedRegion());
      navigator.back();
    } catch (RecordStoreException e) {
      navigator.showAlert(Lang.tr("settings.error.save_failed"), AlertType.ERROR);
    }
  }
}
