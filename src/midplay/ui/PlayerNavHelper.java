package midplay.ui;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Displayable;
import midplay.MIDPlay;
import midplay.model.Track;
import midplay.model.Tracks;
import midplay.net.JsonOperation;
import midplay.player.PlayerScreen;
import midplay.store.Configuration;
import midplay.store.RecentManager;
import midplay.util.Lang;

public final class PlayerNavHelper {
  /** Screen to restore when the player was opened over an embedded subapp. */
  private static Displayable subappReturnScreen;

  /** Brings that subapp back to life after the player closes. */
  private static Runnable subappReturnAction;

  private PlayerNavHelper() {}

  public static void clearSubappReturn() {
    subappReturnScreen = null;
    subappReturnAction = null;
  }

  public static void loadRemotePlaylistTracks(Navigator navigator, String key, String name) {
    MIDPlay.startOperation(
        JsonOperation.getTracks(key, new TracksListForwarder(navigator, name, "status.no_data")));
  }

  public static void loadRemotePlaylistToQueue(Navigator navigator, String key, String name) {
    PlayerScreen playerScreen = MIDPlay.getPlayerScreen();
    int playlistGeneration =
        (playerScreen != null) ? playerScreen.getPlayerGUI().playlistGeneration() : -1;
    MIDPlay.startOperation(
        JsonOperation.getTracks(key, new QueueAppender(navigator, name, playlistGeneration)));
  }

  public static void playTrackFromList(
      String title, Tracks tracks, int index, long positionMicros, Navigator navigator) {
    PlayerScreen playerScreen = MIDPlay.getPlayerScreen();
    if (playerScreen != null) {
      playerScreen.change(title, tracks, index, positionMicros, navigator);
      Displayable previous = navigator.getPrevious();
      if (previous instanceof PlayerScreen) {
        navigator.back();
      } else {
        navigator.forward(playerScreen);
      }
    } else {
      playerScreen = new PlayerScreen(title, tracks, index, positionMicros, navigator);
      MIDPlay.setPlayerScreen(playerScreen);
      navigator.forward(playerScreen);
    }
  }

  public static void playSingleTrack(String title, Track track, Navigator navigator) {
    if (track == null) {
      return;
    }
    RecentManager.getInstance().recordTrack(track);
    final PlayerScreen playerScreen = MIDPlay.getPlayerScreen();
    if (shouldPrepareInBackground(track, playerScreen)) {
      final String tTitle = title;
      final Track tTrack = track;
      final Navigator nav = navigator;
      javax.microedition.lcdui.Command playNow = new javax.microedition.lcdui.Command(Lang.tr("player.play_now"), javax.microedition.lcdui.Command.OK, 1);
      javax.microedition.lcdui.Command prepare = new javax.microedition.lcdui.Command(Lang.tr("player.prepare_background"), javax.microedition.lcdui.Command.SCREEN, 2);
      javax.microedition.lcdui.Alert a = new javax.microedition.lcdui.Alert(null, Lang.tr("player.prepare_background") + "?", null, AlertType.CONFIRMATION);
      a.addCommand(playNow);
      a.addCommand(prepare);
      a.addCommand(Commands.cancel());
      a.setTimeout(javax.microedition.lcdui.Alert.FOREVER);
      a.setCommandListener(new javax.microedition.lcdui.CommandListener() {
        public void commandAction(javax.microedition.lcdui.Command c, javax.microedition.lcdui.Displayable d) {
          if (c.getLabel().equals(Lang.tr("player.play_now"))) {
            nav.dismissAlert();
            Tracks single = new Tracks();
            single.setTracks(new Track[] {tTrack});
            playTrackFromList(tTitle, single, 0, 0L, nav);
          } else if (c.getLabel().equals(Lang.tr("player.prepare_background"))) {
            nav.dismissAlert();
            if (playerScreen.getPlayerGUI().prepareInBackground(tTrack)) {
              nav.showAlert(Lang.tr("player.preparing_background"), AlertType.CONFIRMATION);
            } else {
              Tracks single = new Tracks();
              single.setTracks(new Track[] {tTrack});
              playTrackFromList(tTitle, single, 0, 0L, nav);
            }
          } else {
            nav.dismissAlert();
          }
        }
      });
      navigator.forward(a);
      return;
    }
    Tracks single = new Tracks();
    single.setTracks(new Track[] {track});
    playTrackFromList(title, single, 0, 0L, navigator);
  }

  private static boolean shouldPrepareInBackground(Track track, PlayerScreen playerScreen) {
    if (track == null || playerScreen == null) {
      return false;
    }
    midplay.player.PlayerGUI gui = playerScreen.getPlayerGUI();
    if (gui == null || !gui.isBackgroundLoadingEnabled()) {
      return false;
    }
    // Only when something is currently active; otherwise start playback normally.
    if (!gui.isPlaying() && !gui.hasPlayer() && !gui.isLoading()) {
      return false;
    }
    if (midplay.store.DownloadManager.getInstance().isDownloaded(track)) {
      return false;
    }
    String url = track.getUrl();
    return url != null && (url.startsWith("http://") || url.startsWith("https://"));
  }

  public static void addToQueue(Track[] toAdd, String title, Navigator navigator) {
    if (toAdd == null || toAdd.length == 0) {
      return;
    }
    PlayerScreen playerScreen = MIDPlay.getPlayerScreen();
    if (playerScreen == null) {
      Tracks seeds = new Tracks();
      seeds.setTracks(toAdd);
      playTrackFromList(title, seeds, 0, 0L, navigator);
      return;
    }
    playerScreen.getPlayerGUI().addToQueue(toAdd);
    navigator.showAlert(Lang.tr("queue.added"), AlertType.CONFIRMATION);
  }

  public static void showNowPlaying(Navigator navigator) {
    clearSubappReturn();
    Displayable previous = navigator.getPrevious();
    if (previous instanceof PlayerScreen) {
      navigator.back();
      return;
    }
    PlayerScreen playerScreen = MIDPlay.getPlayerScreen();
    if (playerScreen != null) {
      navigator.forward(playerScreen);
    } else {
      navigator.showAlert(Lang.tr(Configuration.PLAYER_STATUS_STOPPED), AlertType.INFO);
    }
  }

  /** Opens the player over an embedded client and remembers where to return. */
  public static void showNowPlaying(
      Navigator navigator, Displayable returnScreen, Runnable onReturn) {
    clearSubappReturn();
    PlayerScreen playerScreen = MIDPlay.getPlayerScreen();
    if (playerScreen == null) {
      navigator.showAlert(Lang.tr(Configuration.PLAYER_STATUS_STOPPED), AlertType.INFO);
      return;
    }
    subappReturnScreen = returnScreen;
    subappReturnAction = onReturn;
    navigator.forward(playerScreen, returnScreen);
  }

  /**
   * Handles the player's Back command when it was opened over an embedded client.
   *
   * @return true when the subapp return was handled
   */
  public static boolean handlePlayerBack(Navigator navigator) {
    if (subappReturnScreen == null) {
      return false;
    }
    final Runnable action = subappReturnAction;
    clearSubappReturn();
    navigator.back(action);
    return true;
  }
}
