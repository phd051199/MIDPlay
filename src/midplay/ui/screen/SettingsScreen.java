package midplay.ui.screen;

import cc.nnproject.json.JSONObject;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.ChoiceGroup;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.TextField;
import javax.microedition.rms.RecordStoreException;
import midplay.MIDPlay;
import midplay.net.ThemeColorOperation;
import midplay.store.Configuration;
import midplay.store.SettingsManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.util.Lang;
import midplay.util.Utils;

public final class SettingsScreen extends BaseForm {
  private static Image[] themeColorSwatches;

  private final SettingsManager settingsManager;
  private final Listener listener;
  private final String[] availableLanguages = Lang.getAvailableLanguages();

  private ChoiceGroup languageGroup;
  private ChoiceGroup themeModeGroup;
  private ChoiceGroup themeColorGroup;
  private ChoiceGroup serviceGroup;
  private ChoiceGroup qualityGroup;
  private ChoiceGroup imageProxyGroup;
  private ChoiceGroup togglesGroup;
  private ChoiceGroup playerMethodGroup;
  private TextField downloadPathField;
  private TextField proxyField;
  private int autoUpdateIndex;
  private int saveLastSessionIndex;
  private int mpgramAutoLoginIndex;
  private int discordAutoPrepareIndex;
  private int blackberryWifiIndex = -1;
  private int thumbnailsIndex;
  private int abLoopFeatureIndex;
  private int anonymousModeIndex;
  private int proxyHttpsLinksIndex;
  private int backgroundLoadingIndex;

  private String currentLanguage;
  private String currentThemeMode;
  private String currentService;
  private String currentQuality;
  private String currentImageProxy;
  private String savedProxy;
  private int currentAutoUpdate;
  private int currentBlackberryWifi;
  private int currentSaveLastSession;
  private int currentMpgramAutoLogin;
  private int currentDiscordAutoPrepare;
  private int currentThumbnails;
  private int currentAbLoopFeature;
  private int currentAnonymousMode;
  private int currentProxyHttpsLinks;
  private int currentBackgroundLoading;
  private String currentPlayerMethod;
  private String currentDownloadPath;
  private int currentColorIndex;

  public SettingsScreen(Navigator navigator, Listener listener) {
    super(Lang.tr(Configuration.MENU_SETTINGS), navigator);
    this.listener = listener;
    this.settingsManager = SettingsManager.getInstance();
    addComponents();
    loadSettings();
    addCommand(Commands.formSave());
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.formSave()) {
      saveSettings();
    }
  }

  protected boolean onBackPressed() {
    if (!isDirty()) {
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

  private boolean isDirty() {
    if (!currentLanguage.equals(getSelected(languageGroup, availableLanguages, "en"))) {
      return true;
    }
    if (!currentThemeMode.equals(
        getSelected(themeModeGroup, Configuration.ALL_THEME_MODES, Configuration.THEME_LIGHT))) {
      return true;
    }
    if (currentColorIndex != themeColorGroup.getSelectedIndex()) {
      return true;
    }
    if (!currentService.equals(
        getSelected(serviceGroup, Configuration.ALL_SERVICES, Configuration.SERVICE_NCT))) {
      return true;
    }
    if (!currentQuality.equals(
        getSelected(qualityGroup, Configuration.ALL_QUALITIES, Configuration.QUALITY_128))) {
      return true;
    }
    if (!currentImageProxy.equals(
        getSelected(
            imageProxyGroup,
            Configuration.ALL_IMAGE_PROXIES,
            Configuration.DEFAULT_IMAGE_PROXY))) {
      return true;
    }
    if (!currentPlayerMethod.equals(
        getSelected(
            playerMethodGroup,
            Configuration.ALL_PLAYER_METHODS,
            settingsManager.getDefaultPlayerMethod()))) {
      return true;
    }
    String pathValue = downloadPathField.getString().trim();
    if (!currentDownloadPath.equals(pathValue)) {
      return true;
    }
    if (!savedProxy.equals(proxyField.getString().trim())) {
      return true;
    }
    if ((currentProxyHttpsLinks == Configuration.PROXY_HTTPS_LINKS_ON)
        != togglesGroup.isSelected(proxyHttpsLinksIndex)) {
      return true;
    }
    if ((currentBackgroundLoading == Configuration.BACKGROUND_LOADING_ON)
        != togglesGroup.isSelected(backgroundLoadingIndex)) {
      return true;
    }
    if ((currentAutoUpdate == Configuration.AUTO_UPDATE_ENABLED)
        != togglesGroup.isSelected(autoUpdateIndex)) {
      return true;
    }
    if ((currentSaveLastSession == Configuration.SAVE_LAST_SESSION_ON)
        != togglesGroup.isSelected(saveLastSessionIndex)) {
      return true;
    }
    if ((currentMpgramAutoLogin == Configuration.MPGRAM_AUTO_LOGIN_ON)
        != togglesGroup.isSelected(mpgramAutoLoginIndex)) {
      return true;
    }
    if ((currentDiscordAutoPrepare == Configuration.DISCORD_AUTO_PREPARE_ON)
        != togglesGroup.isSelected(discordAutoPrepareIndex)) {
      return true;
    }
    if ((currentThumbnails == Configuration.THUMBNAILS_ON)
        != togglesGroup.isSelected(thumbnailsIndex)) {
      return true;
    }
    if ((currentAbLoopFeature == Configuration.AB_LOOP_FEATURE_ON)
        != togglesGroup.isSelected(abLoopFeatureIndex)) {
      return true;
    }
    if ((currentAnonymousMode == Configuration.ANONYMOUS_MODE_ON)
        != togglesGroup.isSelected(anonymousModeIndex)) {
      return true;
    }
    if (blackberryWifiIndex >= 0
        && (currentBlackberryWifi == Configuration.BLACKBERRY_WIFI_ON)
            != togglesGroup.isSelected(blackberryWifiIndex)) {
      return true;
    }
    return false;
  }

  private static Image[] getThemeColorSwatches() {
    if (themeColorSwatches == null) {
      themeColorSwatches = new Image[Configuration.THEME_COLORS.length];
      for (int i = 0; i < Configuration.THEME_COLORS.length; i++) {
        themeColorSwatches[i] = Utils.createImageFromHex(Configuration.THEME_COLORS[i], 12, 12);
      }
    }
    return themeColorSwatches;
  }

  private void addComponents() {
    languageGroup = createChoiceGroup("settings.language", availableLanguages, "language.");
    themeModeGroup =
        createChoiceGroup(
            "settings.theme_mode", Configuration.ALL_THEME_MODES, "settings.theme_mode_options.");
    serviceGroup = createChoiceGroup("settings.service", Configuration.ALL_SERVICES, null);
    qualityGroup = createChoiceGroup("settings.audio_quality", Configuration.ALL_QUALITIES, null);
    imageProxyGroup =
        createChoiceGroup(
            "settings.image_proxy", Configuration.ALL_IMAGE_PROXIES, null);
    playerMethodGroup =
        createChoiceGroup(
            "settings.player_method",
            Configuration.ALL_PLAYER_METHODS,
            "settings.player_method_options.");

    togglesGroup = new ChoiceGroup(Lang.tr("settings.options"), ChoiceGroup.MULTIPLE);
    autoUpdateIndex = togglesGroup.append(Lang.tr("settings.check_update"), null);
    saveLastSessionIndex = togglesGroup.append(Lang.tr("settings.save_last_session"), null);
    mpgramAutoLoginIndex = togglesGroup.append(Lang.tr("settings.mpgram_auto_login"), null);
    discordAutoPrepareIndex = togglesGroup.append(Lang.tr("settings.discord_auto_prepare"), null);
    thumbnailsIndex = togglesGroup.append(Lang.tr("settings.load_thumbnails"), null);
    abLoopFeatureIndex = togglesGroup.append(Lang.tr("settings.ab_loop"), null);
    anonymousModeIndex = togglesGroup.append(Lang.tr("settings.anonymous_mode"), null);
    proxyHttpsLinksIndex =
        togglesGroup.append(Lang.tr("settings.proxy_https_links"), null);
    backgroundLoadingIndex =
        togglesGroup.append(Lang.tr("settings.background_loading"), null);
    if (Utils.isBlackberry) {
      blackberryWifiIndex = togglesGroup.append(Lang.tr("settings.use_wifi"), null);
    }

    themeColorGroup = new ChoiceGroup(Lang.tr("settings.theme_color"), ChoiceGroup.POPUP);
    Image[] swatches = getThemeColorSwatches();
    for (int i = 0; i < Configuration.THEME_COLOR_NAMES.length; i++) {
      themeColorGroup.append(Configuration.THEME_COLOR_NAMES[i], swatches[i]);
    }

    append(languageGroup);
    append(themeModeGroup);
    append(themeColorGroup);
    append(serviceGroup);
    append(qualityGroup);
    append(imageProxyGroup);
    append(playerMethodGroup);
    append(togglesGroup);

    downloadPathField =
        new TextField(
            Lang.tr("settings.download_path"),
            settingsManager.getCurrentDownloadPath(),
            256,
            TextField.URL);
    append(downloadPathField);

    // Also used by Wattpad; keeping one field avoids conflicting proxy URLs.
    proxyField =
        new TextField(
            Lang.tr("settings.proxy_url"),
            settingsManager.getCurrentHttpProxy(),
            256,
            TextField.URL);
    append(proxyField);
  }

  private ChoiceGroup createChoiceGroup(
      String titleKey, String[] values, String translationPrefix) {
    ChoiceGroup group = new ChoiceGroup(Lang.tr(titleKey), ChoiceGroup.POPUP);
    for (int i = 0; i < values.length; i++) {
      String displayName =
          translationPrefix != null ? Lang.tr(translationPrefix + values[i]) : values[i];
      group.append(displayName, null);
    }
    return group;
  }

  private void loadSettings() {
    currentLanguage = settingsManager.getCurrentLanguage();
    currentThemeMode = settingsManager.getCurrentThemeMode();
    currentService = settingsManager.getCurrentService();
    currentQuality = settingsManager.getCurrentQuality();
    currentImageProxy = settingsManager.getCurrentImageProxy();
    savedProxy = settingsManager.getCurrentHttpProxy();
    currentAutoUpdate = settingsManager.getCurrentAutoUpdate();
    currentBlackberryWifi = settingsManager.getCurrentBlackberryWifi();
    currentSaveLastSession = settingsManager.getCurrentSaveLastSession();
    currentMpgramAutoLogin = settingsManager.getCurrentMpgramAutoLogin();
    currentDiscordAutoPrepare = settingsManager.getCurrentDiscordAutoPrepare();
    currentThumbnails = settingsManager.getCurrentThumbnails();
    currentAbLoopFeature = settingsManager.getCurrentAbLoopFeature();
    currentAnonymousMode = settingsManager.getCurrentAnonymousMode();
    currentProxyHttpsLinks = settingsManager.getCurrentProxyHttpsLinks();
    currentBackgroundLoading = settingsManager.isBackgroundLoadingEnabled()
        ? Configuration.BACKGROUND_LOADING_ON
        : Configuration.BACKGROUND_LOADING_OFF;
    currentPlayerMethod = settingsManager.getCurrentPlayerMethod();
    currentDownloadPath = settingsManager.getCurrentDownloadPath();
    currentColorIndex = settingsManager.getSavedColorIndex();
    selectChoice(languageGroup, availableLanguages, currentLanguage);
    selectChoice(themeModeGroup, Configuration.ALL_THEME_MODES, currentThemeMode);
    selectChoice(
        themeColorGroup,
        Configuration.THEME_COLOR_NAMES,
        Configuration.THEME_COLOR_NAMES[currentColorIndex]);
    selectChoice(serviceGroup, Configuration.ALL_SERVICES, currentService);
    selectChoice(qualityGroup, Configuration.ALL_QUALITIES, currentQuality);
    selectChoice(
        imageProxyGroup,
        Configuration.ALL_IMAGE_PROXIES,
        settingsManager.getCurrentImageProxy());
    selectChoice(playerMethodGroup, Configuration.ALL_PLAYER_METHODS, currentPlayerMethod);
    togglesGroup.setSelectedIndex(
        autoUpdateIndex, currentAutoUpdate == Configuration.AUTO_UPDATE_ENABLED);
    togglesGroup.setSelectedIndex(
        saveLastSessionIndex, currentSaveLastSession == Configuration.SAVE_LAST_SESSION_ON);
    togglesGroup.setSelectedIndex(
        mpgramAutoLoginIndex, currentMpgramAutoLogin == Configuration.MPGRAM_AUTO_LOGIN_ON);
    togglesGroup.setSelectedIndex(
        discordAutoPrepareIndex,
        currentDiscordAutoPrepare == Configuration.DISCORD_AUTO_PREPARE_ON);
    togglesGroup.setSelectedIndex(
        thumbnailsIndex, currentThumbnails == Configuration.THUMBNAILS_ON);
    togglesGroup.setSelectedIndex(
        abLoopFeatureIndex, currentAbLoopFeature == Configuration.AB_LOOP_FEATURE_ON);
    togglesGroup.setSelectedIndex(
        anonymousModeIndex, currentAnonymousMode == Configuration.ANONYMOUS_MODE_ON);
    togglesGroup.setSelectedIndex(
        proxyHttpsLinksIndex,
        currentProxyHttpsLinks == Configuration.PROXY_HTTPS_LINKS_ON);
    togglesGroup.setSelectedIndex(
        backgroundLoadingIndex,
        currentBackgroundLoading == Configuration.BACKGROUND_LOADING_ON);
    if (blackberryWifiIndex >= 0) {
      togglesGroup.setSelectedIndex(
          blackberryWifiIndex, currentBlackberryWifi == Configuration.BLACKBERRY_WIFI_ON);
    }
    downloadPathField.setString(currentDownloadPath);
    proxyField.setString(savedProxy);
  }

  private void selectChoice(ChoiceGroup group, String[] values, String target) {
    for (int i = 0; i < values.length; i++) {
      if (values[i].equals(target)) {
        group.setSelectedIndex(i, true);
        break;
      }
    }
  }

  private void saveSettings() {
    boolean batchActive = false;
    try {
      settingsManager.beginBatch();
      batchActive = true;
      String selectedLang = getSelected(languageGroup, availableLanguages, "en");
      String selectedThemeMode =
          getSelected(themeModeGroup, Configuration.ALL_THEME_MODES, Configuration.THEME_LIGHT);
      String selectedService =
          getSelected(serviceGroup, Configuration.ALL_SERVICES, Configuration.SERVICE_NCT);
      String selectedQuality =
          getSelected(qualityGroup, Configuration.ALL_QUALITIES, Configuration.QUALITY_128);
      String selectedPlayerMethod =
          getSelected(
              playerMethodGroup,
              Configuration.ALL_PLAYER_METHODS,
              settingsManager.getDefaultPlayerMethod());
      int selectedAutoUpdate =
          togglesGroup.isSelected(autoUpdateIndex)
              ? Configuration.AUTO_UPDATE_ENABLED
              : Configuration.AUTO_UPDATE_DISABLED;
      int selectedSaveLastSession =
          togglesGroup.isSelected(saveLastSessionIndex)
              ? Configuration.SAVE_LAST_SESSION_ON
              : Configuration.SAVE_LAST_SESSION_OFF;
      int selectedMpgramAutoLogin =
          togglesGroup.isSelected(mpgramAutoLoginIndex)
              ? Configuration.MPGRAM_AUTO_LOGIN_ON
              : Configuration.MPGRAM_AUTO_LOGIN_OFF;
      int selectedDiscordAutoPrepare =
          togglesGroup.isSelected(discordAutoPrepareIndex)
              ? Configuration.DISCORD_AUTO_PREPARE_ON
              : Configuration.DISCORD_AUTO_PREPARE_OFF;
      int selectedThumbnails =
          togglesGroup.isSelected(thumbnailsIndex)
              ? Configuration.THUMBNAILS_ON
              : Configuration.THUMBNAILS_OFF;
      int selectedAbLoop =
          togglesGroup.isSelected(abLoopFeatureIndex)
              ? Configuration.AB_LOOP_FEATURE_ON
              : Configuration.AB_LOOP_FEATURE_OFF;
      int selectedAnonymousMode =
          togglesGroup.isSelected(anonymousModeIndex)
              ? Configuration.ANONYMOUS_MODE_ON
              : Configuration.ANONYMOUS_MODE_OFF;
      int selectedProxyHttpsLinks =
          togglesGroup.isSelected(proxyHttpsLinksIndex)
              ? Configuration.PROXY_HTTPS_LINKS_ON
              : Configuration.PROXY_HTTPS_LINKS_OFF;
      int selectedBackgroundLoading =
          togglesGroup.isSelected(backgroundLoadingIndex)
              ? Configuration.BACKGROUND_LOADING_ON
              : Configuration.BACKGROUND_LOADING_OFF;
      int selectedBlackberryWifi =
          blackberryWifiIndex >= 0 && togglesGroup.isSelected(blackberryWifiIndex)
              ? Configuration.BLACKBERRY_WIFI_ON
              : Configuration.BLACKBERRY_WIFI_OFF;
      int selectedThemeColor = themeColorGroup.getSelectedIndex();
      boolean hasChanges = false;
      if (!currentLanguage.equals(selectedLang)) {
        hasChanges = true;
        settingsManager.saveLanguage(selectedLang);
        listener.onLanguageChanged(selectedLang);
      }
      boolean hasColorChange = currentColorIndex != selectedThemeColor;
      boolean hasModeChange = !currentThemeMode.equals(selectedThemeMode);
      if (!currentService.equals(selectedService)) {
        hasChanges = true;
        settingsManager.saveService(selectedService);
      }
      if (!currentQuality.equals(selectedQuality)) {
        hasChanges = true;
        settingsManager.saveQuality(selectedQuality);
      }
      String selectedImageProxy =
          getSelected(
              imageProxyGroup,
              Configuration.ALL_IMAGE_PROXIES,
              Configuration.DEFAULT_IMAGE_PROXY);
      if (!currentImageProxy.equals(selectedImageProxy)) {
        hasChanges = true;
        settingsManager.saveImageProxy(selectedImageProxy);
      }
      if (currentAutoUpdate != selectedAutoUpdate) {
        hasChanges = true;
        settingsManager.saveAutoUpdate(selectedAutoUpdate);
      }
      if (currentSaveLastSession != selectedSaveLastSession) {
        hasChanges = true;
        settingsManager.saveSaveLastSession(selectedSaveLastSession);
      }
      if (currentMpgramAutoLogin != selectedMpgramAutoLogin) {
        hasChanges = true;
        settingsManager.saveMpgramAutoLogin(selectedMpgramAutoLogin);
      }
      if (currentDiscordAutoPrepare != selectedDiscordAutoPrepare) {
        hasChanges = true;
        settingsManager.saveDiscordAutoPrepare(selectedDiscordAutoPrepare);
      }
      if (currentThumbnails != selectedThumbnails) {
        hasChanges = true;
        settingsManager.saveThumbnails(selectedThumbnails);
      }
      if (currentAbLoopFeature != selectedAbLoop) {
        hasChanges = true;
        settingsManager.saveAbLoopFeature(selectedAbLoop);
      }
      if (currentAnonymousMode != selectedAnonymousMode) {
        hasChanges = true;
        settingsManager.saveAnonymousMode(selectedAnonymousMode);
      }
      if (currentProxyHttpsLinks != selectedProxyHttpsLinks) {
        hasChanges = true;
        settingsManager.saveProxyHttpsLinks(selectedProxyHttpsLinks);
      }
      if (currentBackgroundLoading != selectedBackgroundLoading) {
        hasChanges = true;
        settingsManager.saveBackgroundLoading(selectedBackgroundLoading);
      }
      if (currentBlackberryWifi != selectedBlackberryWifi) {
        hasChanges = true;
        settingsManager.saveBlackberryWifi(selectedBlackberryWifi);
      }
      if (!currentPlayerMethod.equals(selectedPlayerMethod)) {
        hasChanges = true;
        settingsManager.savePlayerMethod(selectedPlayerMethod);
      }
      String selectedDownloadPath = downloadPathField.getString().trim();
      if (selectedDownloadPath.length() == 0) {
        selectedDownloadPath = Configuration.DEFAULT_DOWNLOAD_PATH;
      }
      if (!currentDownloadPath.equals(selectedDownloadPath)) {
        hasChanges = true;
        settingsManager.saveDownloadPath(selectedDownloadPath);
      }
      String selectedProxy = proxyField.getString().trim();
      if (!savedProxy.equals(selectedProxy)) {
        hasChanges = true;
        settingsManager.saveHttpProxy(selectedProxy);
      }

      settingsManager.endBatch();
      batchActive = false;

      if (hasColorChange || hasModeChange) {
        hasChanges = true;
        handleThemeChanges(selectedThemeMode, selectedThemeColor, hasColorChange, hasModeChange);
      } else if (hasChanges) {
        listener.onSettingsSaved();
      } else {
        navigator.back();
      }
    } catch (RecordStoreException e) {
      navigator.showAlert(Lang.tr("settings.error.save_failed"), AlertType.ERROR);
    } finally {
      if (batchActive) {
        try {
          settingsManager.endBatch();
        } catch (RecordStoreException ignored) {
          // The outer error above already reports a failed save.
        }
      }
    }
  }

  private String getSelected(ChoiceGroup group, String[] values, String defaultValue) {
    int selectedIndex = group.getSelectedIndex();
    return selectedIndex >= 0 ? values[selectedIndex] : defaultValue;
  }

  private void handleThemeChanges(
      String newThemeMode, int newColorIndex, boolean hasColorChange, boolean hasModeChange) {
    if (hasColorChange) {
      loadThemeColors(newColorIndex, newThemeMode, hasModeChange);
    } else if (hasModeChange) {
      saveThemeMode(newThemeMode, true);
    }
  }

  private boolean saveThemeMode(String newThemeMode, boolean notifySaved) {
    try {
      settingsManager.saveTheme(newThemeMode);
      listener.onThemeChanged();
      if (notifySaved) {
        listener.onSettingsSaved();
      }
      return true;
    } catch (RecordStoreException e) {
      navigator.showAlert(Lang.tr("settings.error.save_theme", e.toString()), AlertType.ERROR);
      return false;
    }
  }

  private void loadThemeColors(
      final int selected, final String newThemeMode, final boolean hasModeChange) {
    if (selected < 0 || selected >= Configuration.THEME_COLORS.length) {
      if (hasModeChange) {
        saveThemeMode(newThemeMode, true);
      }
      return;
    }

    String colorHex = Utils.toHexRgb(Configuration.THEME_COLORS[selected]);
    MIDPlay.startOperation(
        new ThemeColorOperation(
            colorHex,
            new ThemeColorOperation.ThemeColorListener() {
              public void onThemeColorsReceived(JSONObject lightColors, JSONObject darkColors) {
                try {
                  settingsManager.saveThemeColors(lightColors, darkColors, selected);
                  if (hasModeChange) {
                    settingsManager.saveTheme(newThemeMode);
                  }
                  settingsManager.loadAndApplyThemeColors();
                  listener.onThemeChanged();
                  listener.onSettingsSaved();
                } catch (Exception e) {
                  navigator.showAlert(
                      Lang.tr("settings.error.save_theme", e.toString()), AlertType.WARNING);
                }
              }

              public void onError(Exception e) {
                if (hasModeChange) {
                  if (saveThemeMode(newThemeMode, false)) {
                    navigator.showAlert(
                        Lang.tr("settings.error.color_update_failed"), AlertType.WARNING);
                  }
                } else {
                  navigator.showAlert(
                      Lang.tr("settings.error.load_theme", e.toString()), AlertType.ERROR);
                }
              }
            }));
  }

  public interface Listener {
    void onLanguageChanged(String selectedLang);

    void onThemeChanged();

    void onSettingsSaved();
  }
}
