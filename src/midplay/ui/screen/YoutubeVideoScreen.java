package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.ImageItem;
import javax.microedition.lcdui.StringItem;
import midplay.MIDPlay;
import midplay.model.Track;
import midplay.net.BinaryImageLoadOperation;
import midplay.net.YoutubeApi;
import midplay.store.YoutubeFavoritesManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.DownloadActions;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.ui.Sharing;
import midplay.util.Lang;
import midplay.util.Utils;

/** Details of one YouTube video, with actions to play the MP3, download it and save a favorite. */
public final class YoutubeVideoScreen extends BaseForm {
  private final String[] video;
  private final ImageItem imageItem = new ImageItem(null, null, ImageItem.LAYOUT_CENTER, null);
  private final StringItem content = new StringItem(null, "");
  private final Command playCommand;
  private final Command videoCommand;
  private final Command downloadCommand;
  private final Command saveCommand;
  private final Command removeSavedCommand;
  private final Command shareCommand;
  private final Command browserCommand;

  public YoutubeVideoScreen(Navigator navigator, String[] video) {
    super(Lang.tr("youtube.title"), navigator);
    this.video = normalize(video);
    if (value(YoutubeApi.VIDEO_THUMB).length() > 0) {
      append(imageItem);
    }
    content.setText(YoutubeApi.videoDetails(this.video));
    append(content);

    playCommand = new Command(Lang.tr("youtube.play"), Command.SCREEN, 1);
    videoCommand = new Command(Lang.tr("youtube.play_video"), Command.SCREEN, 2);
    downloadCommand = new Command(Lang.tr("youtube.download"), Command.SCREEN, 2);
    saveCommand = new Command(Lang.tr("youtube.save"), Command.SCREEN, 3);
    removeSavedCommand = new Command(Lang.tr("youtube.remove_saved"), Command.SCREEN, 3);
    shareCommand = new Command(Lang.tr("youtube.share"), Command.SCREEN, 4);
    browserCommand = new Command(Lang.tr("youtube.open_browser"), Command.SCREEN, 5);

    if (value(YoutubeApi.VIDEO_ID).length() > 0) {
      addCommand(playCommand);
      addCommand(videoCommand);
      addCommand(downloadCommand);
      addCommand(saveCommand);
      addCommand(shareCommand);
      addCommand(browserCommand);
      updateSaveCommands();
      loadImage();
    }
    addCommand(Commands.playerNowPlaying());
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.playerNowPlaying()) {
      PlayerNavHelper.showNowPlaying(navigator);
    } else if (c == playCommand) {
      play();
    } else if (c == videoCommand) {
      playVideo();
    } else if (c == downloadCommand) {
      DownloadActions.downloadTrack(navigator, toTrack());
    } else if (c == saveCommand) {
      save();
    } else if (c == removeSavedCommand) {
      YoutubeFavoritesManager.getInstance().removeVideo(value(YoutubeApi.VIDEO_ID));
      updateSaveCommands();
      navigator.showAlert(Lang.tr("youtube.removed_saved"), AlertType.CONFIRMATION);
    } else if (c == shareCommand) {
      Sharing.toMPGram(
          this,
          value(YoutubeApi.VIDEO_TITLE)
              + "\n"
              + YoutubeApi.watchUrl(value(YoutubeApi.VIDEO_ID)));
    } else if (c == browserCommand) {
      openBrowser();
    }
  }

  private void play() {
    Track track = toTrack();
    if (track == null) {
      return;
    }
    String title = value(YoutubeApi.VIDEO_TITLE);
    PlayerNavHelper.playSingleTrack(
        title.length() == 0 ? value(YoutubeApi.VIDEO_ID) : title, track, navigator);
  }

  private void playVideo() {
    String id = value(YoutubeApi.VIDEO_ID);
    if (id.length() == 0) {
      return;
    }
    String title = value(YoutubeApi.VIDEO_TITLE);
    if (title.length() == 0) {
      title = id;
    }
    navigator.forward(
        new VideoPlayerCanvas(title, YoutubeApi.videoStreamUrl(id), navigator));
  }

  private Track toTrack() {
    String id = value(YoutubeApi.VIDEO_ID);
    if (id.length() == 0) {
      return null;
    }
    String title = value(YoutubeApi.VIDEO_TITLE);
    if (title.length() == 0) {
      title = id;
    }
    return new Track(
        "youtube_" + id,
        title,
        YoutubeApi.audioUrl(id),
        YoutubeApi.parseDurationSeconds(value(YoutubeApi.VIDEO_DURATION)),
        value(YoutubeApi.VIDEO_CHANNEL),
        YoutubeApi.thumbnailUrl(id));
  }

  private void save() {
    int result = YoutubeFavoritesManager.getInstance().saveVideo(video);
    updateSaveCommands();
    if (result == YoutubeFavoritesManager.ALREADY_EXISTS) {
      navigator.showAlert(Lang.tr("youtube.already_saved"), AlertType.INFO);
    } else if (result == YoutubeFavoritesManager.SUCCESS) {
      navigator.showAlert(Lang.tr("youtube.saved"), AlertType.CONFIRMATION);
    } else {
      navigator.showAlert(Lang.tr("youtube.save_error"), AlertType.ERROR);
    }
  }

  private void updateSaveCommands() {
    if (YoutubeFavoritesManager.getInstance().isSaved(value(YoutubeApi.VIDEO_ID))) {
      removeCommand(saveCommand);
      addCommand(removeSavedCommand);
    } else {
      removeCommand(removeSavedCommand);
      addCommand(saveCommand);
    }
  }

  private void openBrowser() {
    try {
      MIDPlay.getInstance().openExternalUrl(YoutubeApi.watchUrl(value(YoutubeApi.VIDEO_ID)));
    } catch (Exception e) {
      navigator.showAlert(Lang.tr("youtube.browser_error"), AlertType.ERROR);
    }
  }

  private void loadImage() {
    String thumb = value(YoutubeApi.VIDEO_THUMB);
    if (thumb.length() == 0) {
      return;
    }
    MIDPlay.startOperation(
        new BinaryImageLoadOperation(
            YoutubeApi.imageUrl(thumb),
            new BinaryImageLoadOperation.Listener() {
              public void onImageLoaded(final Image image) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        imageItem.setImage(Utils.resizeImageToFitInside(image, 180, 220));
                      }
                    });
              }

              public void onImageLoadError(Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        removeImageItem();
                      }
                    });
              }
            }));
  }

  /** Removes the image slot when there is no picture to show. */
  private void removeImageItem() {
    try {
      if (size() > 0 && get(0) == imageItem) {
        delete(0);
      }
    } catch (Exception e) {
    }
  }

  private String value(int index) {
    if (index < 0 || index >= video.length || video[index] == null) {
      return "";
    }
    return video[index];
  }

  private static String[] normalize(String[] row) {
    String[] result = new String[YoutubeApi.VIDEO_SIZE];
    if (row != null) {
      for (int i = 0; i < result.length && i < row.length; i++) {
        result[i] = row[i] == null ? "" : row[i];
      }
    }
    for (int i = 0; i < result.length; i++) {
      if (result[i] == null) {
        result[i] = "";
      }
    }
    return result;
  }
}
