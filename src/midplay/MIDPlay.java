package midplay;

import java.io.IOException;
import javax.microedition.io.ConnectionNotFoundException;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.ImageItem;
import javax.microedition.lcdui.List;
import javax.microedition.midlet.MIDlet;
import javax.microedition.midlet.MIDletStateChangeException;
import javax.microedition.rms.RecordStore;
import midplay.model.Tracks;
import midplay.opentty.OpenTTY;
import midplay.net.CheckUpdateOperation;
import midplay.net.JsonOperation;
import midplay.net.NetworkOperation;
import midplay.player.PlayerGUI;
import midplay.player.PlayerScreen;
import midplay.store.Configuration;
import midplay.store.DownloadManager;
import midplay.store.FavoritesManager;
import midplay.store.HistoryPrivacy;
import midplay.store.JsonRecordStore;
import midplay.store.LastSessionManager;
import midplay.store.NotesManager;
import midplay.store.RecentManager;
import midplay.store.SettingsManager;
import midplay.store.TasksManager;
import midplay.ui.Commands;
import midplay.ui.MainMenuScreen;
import midplay.ui.MenuManager;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.ui.PlaylistsListForwarder;
import midplay.ui.UriRouter;
import midplay.ui.screen.EqualizerScreen;
import midplay.ui.screen.FavoritesScreen;
import midplay.ui.screen.RecentListScreen;
import midplay.ui.screen.SearchScreen;
import midplay.ui.screen.SettingsScreen;
import midplay.ui.screen.DownloadsScreen;
import midplay.ui.screen.FileBrowserScreen;
import midplay.ui.screen.OpenUriScreen;
import midplay.ui.screen.NotesScreen;
import midplay.ui.screen.TasksScreen;
import midplay.ui.screen.PinterestScreen;
import midplay.ui.screen.RedditScreen;
import midplay.ui.screen.WattpadScreen;
import midplay.ui.screen.YoutubeScreen;
import midplay.ui.screen.TeleprompterScreen;
import midplay.util.Lang;
import midplay.util.Utils;
import mpgram.MP;
import githubj2me.GH;

public class MIDPlay extends MIDlet implements MainMenuScreen.MenuHost, MP.Host, GH.Host, OpenTTY.Host {
  private static NetworkOperation operation;
  public static String APP_VERSION = "1.0";
  private static PlayerScreen playerScreen;
  private static MIDPlay instance;

  public static synchronized void startOperation(NetworkOperation op) {
    if (operation != null) {
      operation.stop();
    }
    operation = op;
    operation.start();
  }

  public static synchronized void cancelOperation() {
    if (operation != null) {
      operation.stop();
      operation = null;
    }
  }

  /** Name of the network operation currently running, or null when the queue is idle. */
  public static synchronized String getRunningOperationName() {
    if (operation == null || !operation.isRunning()) {
      return null;
    }
    String name = operation.getClass().getName();
    int dot = name.lastIndexOf('.');
    return dot >= 0 ? name.substring(dot + 1) : name;
  }

  public static PlayerScreen getPlayerScreen() {
    return playerScreen;
  }

  public static void setPlayerScreen(PlayerScreen ps) {
    playerScreen = ps;
  }

  /** Opens the player canvas after a command issued from an embedded subapp. */
  public void openNowPlayingFromDiscord() {
    PlayerNavHelper.showNowPlaying(navigator);
  }

  /** Opens the player over a suspended subapp and returns to its screen on Back. */
  public void openNowPlayingFromSubapp(Displayable returnScreen, Runnable onReturn) {
    PlayerNavHelper.showNowPlaying(navigator, returnScreen, onReturn);
  }

  public static MIDPlay getInstance() {
    return instance;
  }

  private final SettingsManager settingsManager;
  private final Navigator navigator;
  private final MenuManager menuManager;
  private MainMenuScreen mainMenu;
  private OpenTTY openTTY;
  private boolean initialized;
  private Displayable displayBeforePause;
  private boolean resumePlaybackAfterPause;
  private long interruptedPlaybackPosition;

  public MIDPlay() {
    instance = this;
    menuManager = MenuManager.getInstance();
    settingsManager = SettingsManager.getInstance();
    navigator = new Navigator(this);
    registerMenuActions();
    registerSubApps();
  }

  private void registerMenuActions() {
    registerMenuAction(Configuration.MENU_SEARCH);
    registerMenuAction(Configuration.MENU_FAVORITES);
    registerMenuAction(Configuration.MENU_DISCOVER_PLAYLISTS);
    registerMenuAction(Configuration.MENU_RECENT);
    registerMenuAction(Configuration.MENU_DOWNLOADS);
    registerMenuAction(Configuration.MENU_FILES);
    registerMenuAction(Configuration.MENU_SETTINGS);
    registerMenuAction(Configuration.MENU_ABOUT);
    registerMenuAction(Configuration.MENU_EQUALIZER);
    registerMenuAction(Configuration.MENU_MPGRAM);
    registerMenuAction(Configuration.MENU_GITHUB);
    registerMenuAction(Configuration.MENU_DISCORD);
    registerMenuAction(Configuration.MENU_DISCOFI);
    registerMenuAction(Configuration.MENU_OPENTTY);
    registerMenuAction(Configuration.MENU_NOTES);
    registerMenuAction(Configuration.MENU_TASKS);
    registerMenuAction(Configuration.MENU_WATTPAD);
    registerMenuAction(Configuration.MENU_PINTEREST);
    registerMenuAction(Configuration.MENU_REDDIT);
    registerMenuAction(Configuration.MENU_YOUTUBE);
    registerMenuAction(Configuration.MENU_TELEPROMPTER);
  }

  private void registerMenuAction(final String key) {
    menuManager.registerAction(
        key,
        new Runnable() {
          public void run() {
            openInternalKey(key);
          }
        });
  }

  /** Registers the embedded subapps shown and killed from the hidden htop screen. */
  private void registerSubApps() {
    SubAppManager.register(
        new SubAppManager.SubApp() {
          public String getNameKey() {
            return "subapp.mpgram";
          }

          public boolean isRunning() {
            return MP.isRunning();
          }

          public void kill() {
            MP.kill();
          }
        });
    SubAppManager.register(
        new SubAppManager.SubApp() {
          public String getNameKey() {
            return "subapp.github";
          }

          public boolean isRunning() {
            return GH.isRunning();
          }

          public void kill() {
            GH.kill();
          }
        });
    SubAppManager.register(
        new SubAppManager.SubApp() {
          public String getNameKey() {
            return "subapp.discord";
          }

          public boolean isRunning() {
            return discordj2me.App.isRunning();
          }

          public void kill() {
            discordj2me.App.kill();
          }
        });
    SubAppManager.register(
        new SubAppManager.SubApp() {
          public String getNameKey() {
            return "subapp.discofi";
          }

          public boolean isRunning() {
            return discofi.App.isRunning();
          }

          public void kill() {
            discofi.App.kill();
          }
        });
    SubAppManager.register(
        new SubAppManager.SubApp() {
          public String getNameKey() {
            return "subapp.opentty";
          }

          public boolean isRunning() {
            return openTTY != null;
          }

          public void kill() {
            if (openTTY != null) {
              openTTY.kill();
              openTTY = null;
            }
          }
        });
  }

  public void openUri() {
    navigator.forward(new OpenUriScreen(navigator));
  }

  public void openNotePickerForMPGram(String peerId, String topMessageId) {
    Display.getDisplay(this).setCurrent(new MPGramNotePicker(peerId, topMessageId));
  }

  public void openSessionNotePickerForMPGram() {
    Display.getDisplay(this).setCurrent(new MPGramSessionNotePicker());
  }

  public boolean saveMPGramMessageAsNote(String text) {
    try {
      NotesManager.getInstance().create(text == null ? "" : text);
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  public boolean saveMPGramSessionCodeAsNote(String text) {
    try {
      NotesManager.Note note = NotesManager.getInstance().create(text == null ? "" : text);
      NotesManager.getInstance().updateCustomTitle(note.id, Lang.tr("mpgram.session_code_note_title"));
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  public void openTokenNotePicker(int apiMode) {
    Display.getDisplay(this).setCurrent(new GitHubTokenNotePicker(apiMode));
  }

  public void openMIDPlayNowPlayingFromMPGram() {
    openNowPlaying();
  }

  public void openMIDPlayNowPlayingFromGH() {
    openNowPlaying();
  }

  public void openGitHubLinkFromMPGram(final String url) {
    GH.open(
        this,
        new Runnable() {
          public void run() {
            MP.returnToCurrentChat();
          }
        });
    GH.openExternalUrl(url);
  }

  public void openWattpadLinkFromMPGram(String url) {
    UriRouter.open(navigator, url);
  }

  public void openPinterestLinkFromMPGram(String url) {
    UriRouter.open(navigator, url);
  }

  public void openPinterestLinkFromGH(String url) {
    UriRouter.open(navigator, url);
  }

  public void openRedditLinkFromMPGram(String url) {
    UriRouter.open(navigator, url);
  }

  public void openRedditLinkFromGH(String url) {
    UriRouter.open(navigator, url);
  }

  public void openWattpadLinkFromGH(String url) {
    UriRouter.open(navigator, url);
  }

  public void openTelegramLink(String url) {
    MP.openLinkFromHost(
        this,
        url,
        new Runnable() {
          public void run() {
            GH.returnToCurrent();
          }
        });
  }

  public String getHostLanguage() {
    return Lang.getCurrentLang();
  }

  /**
   * Opens an external URL, routing https through the configured proxy when the user enabled it.
   * Also implements the external-link bridge declared by the embedded subapps.
   */
  public boolean openExternalUrl(String url) throws ConnectionNotFoundException {
    return platformRequest(settingsManager.routeExternalUrl(url));
  }

  /** Opens a URI through the shared router, falling back to the platform browser. */
  public void openUri(String uri) throws ConnectionNotFoundException {
    if (UriRouter.open(navigator, uri)) {
      return;
    }
    openExternalUrl(uri);
  }

  /** Link bridge used by the subapps; returns true when MIDPlay handled the URL itself. */
  public boolean openSharedLink(String url) {
    return UriRouter.openShared(navigator, url);
  }

  /** Opens a GitHub URL inside the GitHub client, returning to the menu when it closes. */
  public void openGitHubUri(final String url) {
    GH.open(
        this,
        new Runnable() {
          public void run() {
            Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
          }
        });
    GH.openExternalUrl(url);
  }

  /** Opens a Telegram link inside MPGram, returning to the menu when it closes. */
  public void openTelegramUri(String url) {
    MP.openLinkFromHost(
        this,
        url,
        new Runnable() {
          public void run() {
            Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
          }
        });
  }

  /**
   * Opens one of MIDPlay's own screens when the user types a shortcut in Open URI. Returns {@code
   * false} when the text is not a known shortcut, so the caller can treat it as a real URI.
   *
   * <p>Accepted shortcuts: {@code wattpad}, {@code pinterest}, {@code reddit}, {@code youtube},
   * {@code mpgram}, {@code notes}, {@code tasks} and {@code playing}. The {@code htop} diagnostic
   * and the {@code speedtest} tool are handled by the Open URI screen itself.
   */
  public boolean openInternalUri(String uri) {
    String key = internalUriKey(uri);
    if (key == null) {
      return false;
    }
    openInternalKey(key);
    return true;
  }

  private static String internalUriKey(String uri) {
    String key = uri == null ? "" : uri.trim();
    if (key.equalsIgnoreCase("wattpad")) {
      return Configuration.MENU_WATTPAD;
    }
    if (key.equalsIgnoreCase("pinterest")) {
      return Configuration.MENU_PINTEREST;
    }
    if (key.equalsIgnoreCase("reddit")) {
      return Configuration.MENU_REDDIT;
    }
    if (key.equalsIgnoreCase("youtube") || key.equalsIgnoreCase("yt")) {
      return Configuration.MENU_YOUTUBE;
    }
    if (key.equalsIgnoreCase("mpgram")) {
      return Configuration.MENU_MPGRAM;
    }
    if (key.equalsIgnoreCase("discord")) {
      return Configuration.MENU_DISCORD;
    }
    if (key.equalsIgnoreCase("discofi")) {
      return Configuration.MENU_DISCOFI;
    }
    if (key.equalsIgnoreCase("opentty")) {
      return Configuration.MENU_OPENTTY;
    }
    if (key.equalsIgnoreCase("notes")) {
      return Configuration.MENU_NOTES;
    }
    if (key.equalsIgnoreCase("tasks")) {
      return Configuration.MENU_TASKS;
    }
    if (key.equalsIgnoreCase("playing")) {
      return Configuration.MENU_NOW_PLAYING;
    }
    if (key.equalsIgnoreCase("teleprompter")) {
      return Configuration.MENU_TELEPROMPTER;
    }
    return null;
  }

  private void openInternalKey(String key) {
    if (Configuration.MENU_SEARCH.equals(key)) {
      goToSearchScreen();
    } else if (Configuration.MENU_FAVORITES.equals(key)) {
      goToFavoritesScreen();
    } else if (Configuration.MENU_DISCOVER_PLAYLISTS.equals(key)) {
      goToDiscoverPlaylistsScreen();
    } else if (Configuration.MENU_RECENT.equals(key)) {
      goToRecentScreen();
    } else if (Configuration.MENU_DOWNLOADS.equals(key)) {
      goToDownloadsScreen();
    } else if (Configuration.MENU_FILES.equals(key)) {
      goToFileBrowserScreen();
    } else if (Configuration.MENU_SETTINGS.equals(key)) {
      goToSettingsScreen();
    } else if (Configuration.MENU_ABOUT.equals(key)) {
      goToAboutScreen();
    } else if (Configuration.MENU_EQUALIZER.equals(key)) {
      goToEqualizerScreen();
    } else if (Configuration.MENU_WATTPAD.equals(key)) {
      goToWattpadScreen();
    } else if (Configuration.MENU_PINTEREST.equals(key)) {
      goToPinterestScreen();
    } else if (Configuration.MENU_REDDIT.equals(key)) {
      goToRedditScreen();
    } else if (Configuration.MENU_YOUTUBE.equals(key)) {
      goToYoutubeScreen();
    } else if (Configuration.MENU_MPGRAM.equals(key)) {
      openMPGram();
    } else if (Configuration.MENU_GITHUB.equals(key)) {
      openGitHubJ2ME();
    } else if (Configuration.MENU_DISCORD.equals(key)) {
      openDiscordJ2ME();
    } else if (Configuration.MENU_DISCOFI.equals(key)) {
      openDiscofi();
    } else if (Configuration.MENU_OPENTTY.equals(key)) {
      openOpenTTY();
    } else if (Configuration.MENU_NOTES.equals(key)) {
      goToNotesScreen();
    } else if (Configuration.MENU_TASKS.equals(key)) {
      goToTasksScreen();
    } else if (Configuration.MENU_NOW_PLAYING.equals(key)) {
      openNowPlaying();
    } else if (Configuration.MENU_TELEPROMPTER.equals(key)) {
      goToTeleprompterScreen();
    }
  }

  private void openMPGram() {
    MP.open(
        this,
        new Runnable() {
          public void run() {
            Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
          }
        });
  }

  private void openGitHubJ2ME() {
    GH.open(
        this,
        new Runnable() {
          public void run() {
            Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
          }
        });
  }

  private void openDiscordJ2ME() {
    discordj2me.App.setHostLanguage(Lang.getCurrentLang());
    discordj2me.App.setHostBridge(DiscordHostBridge.getInstance());
    discordj2me.App.open(
        this,
        new Runnable() {
          public void run() {
            Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
          }
        });
  }

  private void openDiscofi() {
    discofi.App.setHostBridge(DiscofiHostBridge.getInstance());
    discofi.App.open(
        this,
        new Runnable() {
          public void run() {
            Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
          }
        });
  }

  private void openOpenTTY() {
    if (openTTY == null) {
      openTTY =
          new OpenTTY(
              this,
              new Runnable() {
                public void run() {
                  Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
                }
              });
    }
    openTTY.registerHostScreen(mainMenu);
    openTTY.open();
  }

  private void loadIcons() {
    try {
      Configuration.loadIcons();
    } catch (IOException e) {
      showError(e.toString());
    }
  }

  /** One-time cleanup of the RMS area used by the removed statistics screen. */
  private static void removeLegacyStatsStore() {
    try {
      RecordStore.deleteRecordStore("storage.stats");
    } catch (Throwable t) {
      // Already gone or inaccessible; nothing else to do.
    }
  }

  protected void startApp() throws MIDletStateChangeException {
    if (initialized) {
      final Displayable restore = displayBeforePause;
      final boolean resumePlayback = resumePlaybackAfterPause;
      final long position = interruptedPlaybackPosition;
      displayBeforePause = null;
      resumePlaybackAfterPause = false;
      interruptedPlaybackPosition = 0L;
      Display.getDisplay(this).callSerially(
          new Runnable() {
            public void run() {
              if (restore != null) {
                Display.getDisplay(MIDPlay.this).setCurrent(restore);
              }
              if (resumePlayback && playerScreen != null) {
                PlayerGUI gui = playerScreen.getPlayerGUI();
                if (gui != null) {
                  gui.resumeAfterInterruption(position);
                }
              }
            }
          });
      return;
    }
    APP_VERSION = getAppProperty("MIDlet-Version");
    removeLegacyStatsStore();
    try {
      settingsManager.loadSettings();
    } catch (Throwable t) {
      // A corrupt settings record must never stop the MIDlet from starting.
    }
    try {
      loadIcons();
    } catch (Throwable t) {
    }
    mainMenu = new MainMenuScreen(navigator, menuManager, this);
    navigator.forward(mainMenu);
    try {
      maybeOfferResume();
    } catch (Throwable t) {
    }
    try {
      if (settingsManager.getCurrentMpgramAutoLogin() == Configuration.MPGRAM_AUTO_LOGIN_ON
          && MP.hasSavedSession()) {
        navigator.callSerially(
            new Runnable() {
              public void run() {
                MP.warmUp(MIDPlay.this);
              }
            });
      }
    } catch (Throwable t) {
    }
    try {
      if (settingsManager.getCurrentDiscordAutoPrepare()
          == Configuration.DISCORD_AUTO_PREPARE_ON) {
        navigator.callSerially(
            new Runnable() {
              public void run() {
                discordj2me.App.setHostLanguage(Lang.getCurrentLang());
                discordj2me.App.setHostBridge(DiscordHostBridge.getInstance());
                discordj2me.App.warmUp(MIDPlay.this);
                discofi.App.setHostBridge(DiscofiHostBridge.getInstance());
                discofi.App.warmUp(MIDPlay.this);
              }
            });
      }
    } catch (Throwable t) {
    }
    try {
      if (settingsManager.getEconomyMode() == Configuration.ECONOMY_MODE_ON) {
        MP.setEconomyMode(true);
        discordj2me.App.setEconomyMode(true);
      }
    } catch (Throwable t) {
    }
    try {
      autoCheckForUpdate();
    } catch (Throwable t) {
    }
    initialized = true;
  }

  private void maybeOfferResume() {
    LastSessionManager session = LastSessionManager.getInstance();
    if (!session.hasSession()) {
      return;
    }
    final String title = session.getTitle();
    final Tracks tracks = session.getTracks();
    final int index = session.getIndex();
    final long position = session.getPosition();
    session.clear();
    if (tracks == null || tracks.getTracks() == null || tracks.getTracks().length == 0) {
      return;
    }
    navigator.showConfirmationAlert(
        Lang.tr("session.resume_prompt"),
        new Runnable() {
          public void run() {
            PlayerNavHelper.playTrackFromList(title, tracks, index, position, navigator);
          }
        });
  }

  public void pauseApp() {
    try {
      if (openTTY != null) {
        openTTY.pause();
      }
    } catch (Exception e) {
    }
    try {
      displayBeforePause = Display.getDisplay(this).getCurrent();
      if (playerScreen != null) {
        PlayerGUI gui = playerScreen.getPlayerGUI();
        if (gui != null) {
          interruptedPlaybackPosition = gui.pauseForInterruption();
          resumePlaybackAfterPause = interruptedPlaybackPosition >= 0L;
        }
      }
    } catch (Exception e) {
    }
    try {
      JsonRecordStore.flushAll();
    } catch (Exception e) {
    }
  }

  public void destroyApp(boolean unconditional) {
    try {
      if (openTTY != null) {
        openTTY.shutdown();
      }
    } catch (Exception e) {
    }
    try {
      cancelOperation();
    } catch (Exception e) {
    }
    try {
      if (playerScreen != null) {
        PlayerGUI gui = playerScreen.getPlayerGUI();
        if (gui != null) {
          Tracks current = gui.getCurrentTracks();
          if (current != null && current.getTracks() != null && current.getTracks().length > 0) {
            if (SettingsManager.getInstance().getCurrentSaveLastSession()
                == Configuration.SAVE_LAST_SESSION_ON) {
              try {
                LastSessionManager.getInstance()
                    .save(
                        playerScreen.getTitle(),
                        current,
                        gui.getCurrentIndex(),
                         Math.max(gui.getCurrentTime(), gui.getLastKnownMediaTime()));
              } catch (Exception e) {
              }
            }
          }
        }
        try {
          playerScreen.close();
        } catch (Exception e) {
        }
        if (gui != null) {
          gui.cleanup();
        }
        playerScreen = null;
      }
    } catch (Exception e) {
    }
    try {
      JsonRecordStore.flushAll();
    } catch (Exception e) {
    }
    try {
      SettingsManager.getInstance().cleanup();
    } catch (Exception e) {
    }
    try {
      FavoritesManager.getInstance().close();
    } catch (Exception e) {
    }
    try {
      MenuManager.getInstance().close();
    } catch (Exception e) {
    }
    try {
      LastSessionManager.getInstance().close();
    } catch (Exception e) {
    }
    try {
      RecentManager.getInstance().close();
    } catch (Exception e) {
    }
    try {
      DownloadManager.getInstance().cleanup();
    } catch (Exception e) {
    }
  }

  public void exitApp() {
    showExitConfirmation();
  }

  public void checkForUpdate() {
    performUpdateCheck(true);
  }

  public void openNowPlaying() {
    goToPlayerScreen();
  }

  private void goToPlayerScreen() {
    PlayerNavHelper.clearSubappReturn();
    PlayerScreen currentPlayerScreen = getPlayerScreen();
    if (currentPlayerScreen != null) {
      navigator.forward(currentPlayerScreen);
    } else {
      navigator.showAlert(Lang.tr(Configuration.PLAYER_STATUS_STOPPED), AlertType.INFO);
    }
  }

  private void goToSearchScreen() {
    SearchScreen searchScreen = new SearchScreen(navigator);
    navigator.forward(searchScreen);
  }

  private void goToDiscoverPlaylistsScreen() {
    navigator.showLoadingAlert(Lang.tr("status.loading"));
    MIDPlay.startOperation(
        JsonOperation.getHotPlaylists(
            new PlaylistsListForwarder(
                navigator, Lang.tr(Configuration.MENU_DISCOVER_PLAYLISTS), "status.no_data")));
  }

  private void goToAboutScreen() {
    Form f = new Form(Lang.tr(Configuration.MENU_ABOUT));

    try {
      Image appIcon = Image.createImage("/Icon.png");
      ImageItem iconItem = new ImageItem(null, appIcon, ImageItem.LAYOUT_LEFT, null);
      f.append(iconItem);
      f.append("\n");
    } catch (Exception e) {
      e.printStackTrace();
    }
    f.append(getAppProperty("MIDlet-Name") + "\n");
    f.append("Version " + APP_VERSION + "\n");
    f.append("Author: " + getAppProperty("MIDlet-Vendor") + "\n");
    f.append("Maintained by: Mr Lima\n");
    f.append("Contributors: " + "symbuzzer, GoldenDragon, Spajciuch, gtrxAC\n");
    f.append("This fork is based on MIDPlay 1.7.2\n");

    final Command subappsCmd = new Command(Lang.tr("menu.subapps_about"), Command.SCREEN, 1);
    f.addCommand(subappsCmd);
    f.addCommand(Commands.back());
    f.setCommandListener(
        new CommandListener() {
          public void commandAction(Command c, Displayable d) {
            if (c == Commands.back()) {
              navigator.back();
            } else if (c == subappsCmd) {
              goToSubAppsAboutScreen();
            }
          }
        });
    navigator.forward(f);
  }

  private void goToSubAppsAboutScreen() {
    final List l = new List(Lang.tr("menu.subapps_about"), List.IMPLICIT);
    l.append("MPGram (1.6.8)", null);
    l.append("Discord J2ME (5.4.0 beta3)", null);
    l.append("Discofi (embedded)", null);
    l.append("GH2ME (0.9.8)", null);
    l.append("OpenTTY (1.19)", null);
    l.addCommand(Commands.back());
    final Runnable returnToAbout = returnToAboutScreen(l);
    l.setCommandListener(new CommandListener() {
      public void commandAction(Command c, Displayable d) {
        if (c == Commands.back()) {
          navigator.back();
          return;
        }
        if (c != List.SELECT_COMMAND) return;
        int i = l.getSelectedIndex();
        if (i == 0) {
          MP.openAboutFromHost(MIDPlay.this, returnToAbout);
        } else if (i == 1) {
          openDiscordAbout(returnToAbout);
        } else if (i == 2) {
          showSimpleAbout("Discofi",
              "Discofi (Discord client)\n"
                  + "Embedded in MIDPlay.\n"
                  + "Author/Owner: gtrxAC\n"
                  + "License: MIT\n"
                  + "Repo: github.com/gtrxAC/discofi");
        } else if (i == 3) {
          GH.openAboutFromHost(MIDPlay.this, returnToAbout);
        } else if (i == 4) {
          showSimpleAbout("OpenTTY",
              "OpenTTY 1.19\n"
                  + "Embedded terminal for MIDPlay.\n"
                  + "Author/Owner: Mr. Lima (mrlima4095)\n"
                  + "License: MIT\n"
                  + "Repo: github.com/mrlima4095/OpenTTY-J2ME");
        }
      }
    });
    navigator.forward(l);
  }

  private Runnable returnToAboutScreen(final Displayable aboutList) {
    return new Runnable() {
      public void run() {
        // Restore the existing list without pushing a new navigator entry.
        Display.getDisplay(MIDPlay.this).setCurrent(aboutList);
      }
    };
  }

  private void openDiscordAbout(final Runnable returnToAbout) {
    discordj2me.App.setHostLanguage(Lang.getCurrentLang());
    discordj2me.App.setHostBridge(DiscordHostBridge.getInstance());
    discordj2me.App.openAboutFromHost(this, returnToAbout);
  }

  private void showSimpleAbout(String title, String text) {
    Form f = new Form(title);
    f.append(text);
    f.addCommand(Commands.back());
    f.setCommandListener(new CommandListener() {
      public void commandAction(Command c, Displayable d) {
        if (c == Commands.back()) navigator.back();
      }
    });
    navigator.forward(f);
  }

  private void goToSettingsScreen() {
    SettingsScreen settingsScreen =
        new SettingsScreen(
            navigator,
            new SettingsScreen.Listener() {
              public void onLanguageChanged(String selectedLang) {
                if (playerScreen != null) {
                  playerScreen.clearCommands();
                  Commands.refresh();
                  playerScreen.addCommands();
                } else {
                  Commands.refresh();
                }
                int index = mainMenu != null ? mainMenu.getSelectedIndex() : -1;
                mainMenu = new MainMenuScreen(navigator, menuManager, MIDPlay.this);
                navigator.clear();
                Display.getDisplay(MIDPlay.this).setCurrent(mainMenu);
                Utils.clampAndSelect(mainMenu, index);
              }

              public void onThemeChanged() {
                try {
                  Configuration.loadPlayerIcons();
                } catch (Exception e) {
                  showError(e.toString());
                }
              }

              public void onSettingsSaved() {
                navigator.showAlert(
                    Lang.tr("settings.status.saved"), AlertType.CONFIRMATION, mainMenu);
              }
            });
    navigator.forward(settingsScreen);
  }

  private void goToEqualizerScreen() {
    navigator.forward(new EqualizerScreen(navigator));
  }

  private void goToFavoritesScreen() {
    FavoritesScreen favoritesScreen = new FavoritesScreen(navigator);
    navigator.forward(favoritesScreen);
  }

  private void goToRecentScreen() {
    RecentListScreen recentScreen = new RecentListScreen(navigator);
    navigator.forward(recentScreen);
  }

  private void goToDownloadsScreen() {
    navigator.forward(new DownloadsScreen(navigator));
  }

  private void goToFileBrowserScreen() {
    navigator.forward(new FileBrowserScreen(navigator));
  }

  private void goToNotesScreen() {
    navigator.forward(new NotesScreen(navigator));
  }

  private void goToTasksScreen() {
    navigator.forward(new TasksScreen(navigator));
  }

  private void goToWattpadScreen() {
    navigator.forward(new WattpadScreen(navigator));
  }

  private void goToPinterestScreen() {
    navigator.forward(new PinterestScreen(navigator));
  }

  private void goToRedditScreen() {
    navigator.forward(new RedditScreen(navigator));
  }

  private void goToYoutubeScreen() {
    navigator.forward(new YoutubeScreen(navigator));
  }

  private void goToTeleprompterScreen() {
    navigator.forward(new TeleprompterScreen(navigator));
  }

  private void showExitConfirmation() {
    navigator.showConfirmationAlert(
        Lang.tr("confirm.exit"),
        new Runnable() {
          public void run() {
            try {
              JsonRecordStore.flushAll();
            } catch (Exception e) {
            }
            notifyDestroyed();
          }
        });
  }

  private void showError(String message) {
    navigator.showAlert(message, AlertType.ERROR);
  }

  private void autoCheckForUpdate() {
    if (settingsManager.getCurrentAutoUpdate() == Configuration.AUTO_UPDATE_ENABLED) {
      performUpdateCheck(false);
    }
  }

  private void performUpdateCheck(final boolean isManual) {
    if (isManual) {
      navigator.showLoadingAlert(Lang.tr("status.loading"));
    }
    MIDPlay.startOperation(
        new CheckUpdateOperation(
            new CheckUpdateOperation.Listener() {
              public void onUpdateAvailable(String updateUrl) {
                if (isManual) {
                  navigator.dismissAlert();
                }
                showUpdateDialog(updateUrl);
              }

              public void onNoUpdateAvailable() {
                if (isManual) {
                  navigator.showAlert(Lang.tr("status.no_updates"), AlertType.CONFIRMATION);
                }
              }

              public void onError(Exception e) {
                showError(e.toString());
              }
            }));
  }

  private void showUpdateDialog(final String updateUrl) {
    navigator.showConfirmationAlert(
        Lang.tr("status.update_available"),
        new Runnable() {
          public void run() {
            try {
              openExternalUrl(updateUrl);
            } catch (ConnectionNotFoundException e) {
              navigator.showAlert(Lang.tr("status.error"), AlertType.ERROR);
            }
          }
        });
  }
}